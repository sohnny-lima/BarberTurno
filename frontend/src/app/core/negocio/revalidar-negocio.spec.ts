import { ActivatedRouteSnapshot, convertToParamMap, Params, UrlSegment } from '@angular/router';
import { revalidarNegocio } from './rutas-negocio';

/** Instantánea mínima de n/:slug con una sección hija y sus queryParams. */
function instantanea(slug: string, seccion: string, query: Params = {}): ActivatedRouteSnapshot {
  const hijo = {
    url: seccion.split('/').map((p) => new UrlSegment(p, {})),
    children: [],
  } as unknown as ActivatedRouteSnapshot;
  return {
    url: [new UrlSegment('n', {}), new UrlSegment(slug, {})],
    children: [hijo],
    queryParams: query,
    queryParamMap: convertToParamMap(query),
  } as unknown as ActivatedRouteSnapshot;
}

describe('revalidarNegocio', () => {
  it('no revalida si solo cambian los filtros de la misma sección', () => {
    expect(
      revalidarNegocio(instantanea('a', 'citas'), instantanea('a', 'citas', { q: 'Ana' })),
    ).toBe(false);
  });
  it('revalida al cambiar de sección, de barbería o de papel', () => {
    expect(revalidarNegocio(instantanea('a', 'citas'), instantanea('a', 'agenda'))).toBe(true);
    expect(revalidarNegocio(instantanea('a', 'citas'), instantanea('b', 'citas'))).toBe(true);
    expect(
      revalidarNegocio(
        instantanea('a', 'reservar'),
        instantanea('a', 'reservar', { papel: 'cliente' }),
      ),
    ).toBe(true);
    expect(revalidarNegocio(instantanea('a', 'clientes'), instantanea('a', 'clientes/7'))).toBe(
      true,
    );
  });
  it('revalida al recargar exactamente la misma URL', () => {
    expect(
      revalidarNegocio(
        instantanea('a', 'citas', { q: 'Ana' }),
        instantanea('a', 'citas', { q: 'Ana' }),
      ),
    ).toBe(true);
  });
});
