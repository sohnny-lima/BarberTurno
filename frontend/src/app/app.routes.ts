import { Routes } from '@angular/router';
import { passwordGuard } from './core/auth/guards';
export const routes: Routes = [
  // Web de ventas (V2-DA-149): cabecera y pie propios, fuera del armazón del panel.
  {
    path: 'para-barberias',
    loadComponent: () =>
      import('./features/comercial/para-barberias').then((m) => m.ParaBarberias),
  },
  {
    path: 'registro-negocio',
    loadComponent: () =>
      import('./features/comercial/registro-negocio').then((m) => m.RegistroNegocio),
  },
  {
    path: 'terminos',
    loadComponent: () => import('./features/comercial/terminos').then((m) => m.Terminos),
  },
  {
    path: '',
    loadComponent: () => import('./layout/shell').then((m) => m.Shell),
    canActivateChild: [passwordGuard],
    loadChildren: () => import('./shell.routes').then((m) => m.rutasShell),
  },
];
