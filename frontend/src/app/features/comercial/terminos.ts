import { ChangeDetectionStrategy, Component } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { MARCA } from '../../core/marca/marca';
import { MarcaProvisional } from '../../core/marca/marca-provisional';

/**
 * Pantalla pública de términos del servicio (`/terminos`, `docs/v2/29-saas-comercial.md` §4 y §8).
 *
 * Muestra explícitamente el aviso «Borrador pendiente de revisión legal» y describe el ciclo de
 * la prueba de 7 días sin tarjeta, el cobro mensual manual, la cancelación sin reembolsos
 * parciales, el modo de solo lectura al vencer y la exportación de datos a Excel.
 */
@Component({
  selector: 'app-terminos',
  imports: [RouterLink, MatButtonModule, MarcaProvisional],
  templateUrl: './terminos.html',
  styleUrl: './terminos.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Terminos {
  /** Configuración de marca central de la plataforma. */
  readonly marca = MARCA;
}
