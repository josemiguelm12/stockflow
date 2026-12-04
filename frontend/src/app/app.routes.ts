import { Routes } from '@angular/router';
import { adminGuard, authGuard, guestGuard } from './core/guards/auth.guards';

export const routes: Routes = [
  { path: 'login', canActivate: [guestGuard], title: 'Iniciar sesión · StockFlow', loadComponent: () => import('./features/auth/login').then((m) => m.LoginPage) },
  { path: 'register', canActivate: [guestGuard], title: 'Registro · StockFlow', loadComponent: () => import('./features/auth/register').then((m) => m.RegisterPage) },
  { path: 'activate', title: 'Activar cuenta · StockFlow', loadComponent: () => import('./features/auth/activate').then((m) => m.ActivatePage) },
  { path: 'forgot-password', title: 'Recuperar contraseña · StockFlow', loadComponent: () => import('./features/auth/forgot-password').then((m) => m.ForgotPasswordPage) },
  { path: 'reset-password', title: 'Nueva contraseña · StockFlow', loadComponent: () => import('./features/auth/reset-password').then((m) => m.ResetPasswordPage) },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./layouts/shell').then((m) => m.Shell),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
      { path: 'dashboard', title: 'Panel · StockFlow', loadComponent: () => import('./features/dashboard/dashboard').then((m) => m.DashboardPage) },
      { path: 'permissions', title: 'Permisos · StockFlow', loadComponent: () => import('./features/permissions/permissions').then((m) => m.PermissionsPage) },
      { path: 'purchase-orders', title: 'Órdenes de compra · StockFlow', loadComponent: () => import('./features/purchase-orders/order-list').then((m) => m.OrderListPage) },
      { path: 'purchase-orders/:id', title: 'Detalle de orden · StockFlow', loadComponent: () => import('./features/purchase-orders/order-detail').then((m) => m.OrderDetailPage) },
      { path: 'documents', title: 'Documentos · StockFlow', loadComponent: () => import('./features/documents/documents').then((m) => m.DocumentsPage) },
      { path: 'notifications', title: 'Notificaciones · StockFlow', loadComponent: () => import('./features/notifications/notifications').then((m) => m.NotificationsPage) },
      { path: 'reports', title: 'Reportes · StockFlow', loadComponent: () => import('./features/reports/reports').then((m) => m.ReportsPage) },
      { path: 'profile', title: 'Mi perfil · StockFlow', loadComponent: () => import('./features/profile/profile').then((m) => m.ProfilePage) },
      { path: 'users', canActivate: [adminGuard], title: 'Usuarios · StockFlow', loadComponent: () => import('./features/users/users').then((m) => m.UsersPage) },
      { path: 'audit', canActivate: [adminGuard], title: 'Auditoría · StockFlow', loadComponent: () => import('./features/audit/audit').then((m) => m.AuditPage) },
      { path: 'outbox', canActivate: [adminGuard], title: 'Cola de correo · StockFlow', loadComponent: () => import('./features/notifications/outbox').then((m) => m.OutboxPage) },
      { path: 'forbidden', title: 'Acceso denegado · StockFlow', loadComponent: () => import('./features/auth/forbidden').then((m) => m.ForbiddenPage) },
    ],
  },
  { path: '**', redirectTo: 'dashboard' },
];
