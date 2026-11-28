import { Injectable } from '@angular/core';

/** Clave de almacenamiento local para la preferencia tipográfica de títulos. */
export const CLAVE_PREFERENCIA_TITULOS = 'bt-diseno.titulos';

/** Opciones admitidas para el tratamiento tipográfico de los títulos. */
export type ModoTitulos = 'cursiva' | 'rectos';

/**
 * Gestiona la preferencia visual de títulos de marca para comparación local.
 *
 * Lee el parámetro de consulta {@code ?titulos=cursiva|rectos} o el valor almacenado en
 * {@code localStorage}, lo persiste bajo la clave {@code bt-diseno.titulos} y lo refleja en
 * {@code document.documentElement.dataset['titulos']}.
 */
@Injectable({ providedIn: 'root' })
export class PreferenciaTitulos {
  /**
   * Inicializa la preferencia tipográfica al arrancar la aplicación.
   */
  constructor() {
    this.iniciar();
  }

  /**
   * Evalúa la URL y el almacenamiento local para sincronizar la preferencia en el elemento raíz.
   */
  private iniciar(): void {
    if (typeof window === 'undefined') return;

    let modoElegido: ModoTitulos | null = null;
    try {
      const parametros = new URLSearchParams(window.location.search);
      const parametro = parametros.get('titulos');
      if (this.esModoValido(parametro)) {
        modoElegido = parametro;
        localStorage.setItem(CLAVE_PREFERENCIA_TITULOS, modoElegido);
      }
    } catch {
      /* Ignora posibles fallos de acceso al objeto window.location */
    }

    if (!modoElegido) {
      try {
        const guardado = localStorage.getItem(CLAVE_PREFERENCIA_TITULOS);
        if (this.esModoValido(guardado)) {
          modoElegido = guardado;
        }
      } catch {
        /* Ignora posibles fallos de acceso a localStorage */
      }
    }

    if (typeof document !== 'undefined') {
      document.documentElement.dataset['titulos'] = modoElegido ?? 'rectos';
    }
  }

  /**
   * Determina si el texto indicado coincide con una opción tipográfica válida.
   *
   * @param valor Cadena recuperada de la URL o del almacenamiento local.
   * @return {@code true} si corresponde a 'cursiva' o 'rectos'; de lo contrario, {@code false}.
   */
  private esModoValido(valor: string | null): valor is ModoTitulos {
    return valor === 'cursiva' || valor === 'rectos';
  }
}
