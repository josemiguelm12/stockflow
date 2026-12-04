import { OrderAction, OrderStatus, PurchaseOrder } from '../../core/models/api.models';

export const ACTION_LABELS: Record<OrderAction, string> = {
  submit: 'Enviar a revisión',
  approve: 'Aprobar',
  receive: 'Marcar como recibida',
  cancel: 'Cancelar orden',
};

export const ALL_ACTIONS: OrderAction[] = ['submit', 'approve', 'receive', 'cancel'];

export const TERMINAL: OrderStatus[] = ['RECEIVED', 'CANCELLED'];

/**
 * Acciones que se ofrecen según estado, rol y propiedad. Es solo una ayuda visual: el backend vuelve a decidir cada
 * transición.
 */
export function availableActions(order: PurchaseOrder, userId: string, isAdmin: boolean): OrderAction[] {
  const owner = order.ownerId === userId;
  const actions: OrderAction[] = [];
  if (order.status === 'DRAFT' && (isAdmin || owner)) {
    if (order.supplierId) {
      actions.push('submit');
    }
    actions.push('cancel');
  }
  if (order.status === 'SUBMITTED' && isAdmin) {
    actions.push('approve', 'cancel');
  }
  if (order.status === 'APPROVED' && isAdmin) {
    actions.push('receive', 'cancel');
  }
  return actions;
}
