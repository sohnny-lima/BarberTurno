import { inject, Injectable } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRouteSnapshot, CanActivateFn, NavigationStart, Router } from '@angular/router';
import { filter, map } from 'rxjs';
import { NegocioActual } from './negocio-actual';

/** Invalida de forma síncrona al empezar a navegar, antes de reutilizar o destruir cualquier vista. */
@Injectable({ providedIn: 'root' })
export class RutasNegocio {
  constructor() {
    const router = inject(Router);
    const negocio = inject(NegocioActual);
    router.events
      .pipe(
        filter((evento) => evento instanceof NavigationStart),
        takeUntilDestroyed(),
      )
      .subscribe((evento) => {
        const arbol = router.parseUrl(evento.url);
        const segmentos = arbol.root.children['primary']?.segments ?? [];
        negocio.seleccionar(
          segmentos[0]?.path === 'n' ? (segmentos[1]?.path ?? null) : null,
          arbol.queryParams['papel'] === 'cliente' ? 'CLIENTE' : 'PERSONAL',
        );
      });
  }
}

export const negocioGuard: CanActivateFn = (ruta) => {
  const negocio = inject(NegocioActual);
  negocio.seleccionar(
    ruta.paramMap.get('slug')!,
    ruta.queryParamMap.get('papel') === 'cliente' ? 'CLIENTE' : 'PERSONAL',
  );
  return negocio.cargar().pipe(map(() => true));
};

/** Ruta completa de un nodo y sus descendientes (segmentos y parámetros de ruta), sin los queryParams. */
function trayecto(nodo: ActivatedRouteSnapshot): string {
  return (
    nodo.url.map((segmento) => segmento.path).join('/') +
    '>' +
    nodo.children.map(trayecto).join('|')
  );
}

/**
 * Decide si el guard de la barbería se vuelve a ejecutar (runGuardsAndResolvers de `n/:slug`).
 * Revalida al cambiar de sección, de barbería o de papel, y al recargar la misma URL; no lo hace cuando
 * solo cambian los filtros de la pantalla (queryParams distintos de `papel`). Revalidar ahí ponía la
 * barbería en «cargando» y destruía la página, que perdía el foco, el estado y repetía peticiones (V2-FN).
 * @param desde instantánea de la ruta `n/:slug` antes de navegar
 * @param hacia instantánea de la ruta `n/:slug` después de navegar
 * @returns false solo si la sección y el papel son los mismos y cambian únicamente los filtros
 */
export function revalidarNegocio(
  desde: ActivatedRouteSnapshot,
  hacia: ActivatedRouteSnapshot,
): boolean {
  const mismoPapel = desde.queryParamMap.get('papel') === hacia.queryParamMap.get('papel');
  const mismosFiltros = JSON.stringify(desde.queryParams) === JSON.stringify(hacia.queryParams);
  return trayecto(desde) !== trayecto(hacia) || !mismoPapel || mismosFiltros;
}
