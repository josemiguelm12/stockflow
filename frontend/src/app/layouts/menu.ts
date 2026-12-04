import { Role } from '../core/models/api.models';

export interface MenuItem { path: string; label: string; icon: string; adminOnly?: boolean; }

const ITEMS: MenuItem[] = [
  { path: '/dashboard', label: 'Panel', icon: 'dashboard' },
  { path: '/purchase-orders', label: 'Órdenes de compra', icon: 'shopping_cart' },
  { path: '/permissions', label: 'Permisos', icon: 'verified_user' },
  { path: '/documents', label: 'Documentos', icon: 'description' },
  { path: '/notifications', label: 'Notificaciones', icon: 'notifications' },
  { path: '/reports', label: 'Reportes', icon: 'bar_chart' },
  { path: '/users', label: 'Usuarios', icon: 'group', adminOnly: true },
  { path: '/audit', label: 'Auditoría', icon: 'history', adminOnly: true },
  { path: '/outbox', label: 'Cola de correo', icon: 'outgoing_mail', adminOnly: true },
  { path: '/profile', label: 'Mi perfil', icon: 'person' },
];

/** El menú solo orienta: guards y backend vuelven a comprobar el rol. */
export function menuFor(role: Role | undefined): MenuItem[] {
  return ITEMS.filter((item) => !item.adminOnly || role === 'ADMIN');
}
