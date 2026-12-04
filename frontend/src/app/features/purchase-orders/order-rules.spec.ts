import { describe, expect, it } from 'vitest';
import { OrderStatus, PurchaseOrder } from '../../core/models/api.models';
import { availableActions } from './order-rules';

const order = (status: OrderStatus, ownerId: string | null = 'me', supplierId: string | null = 's'): PurchaseOrder => ({
  id: 'o', supplierId, ownerId, status, createdAt: '2026-01-01T00:00:00Z', submittedAt: null, approvedAt: null,
});

describe('acciones ofrecidas por estado y rol', () => {
  it('un STANDARD envía o cancela su borrador y nada más', () => {
    expect(availableActions(order('DRAFT'), 'me', false)).toEqual(['submit', 'cancel']);
    expect(availableActions(order('SUBMITTED'), 'me', false)).toEqual([]);
    expect(availableActions(order('DRAFT', 'other'), 'me', false)).toEqual([]);
    expect(availableActions(order('DRAFT', null), 'me', false)).toEqual([]);
  });

  it('sin proveedor no ofrece enviar', () => {
    expect(availableActions(order('DRAFT', 'me', null), 'me', false)).toEqual(['cancel']);
  });

  it('un ADMIN aprueba y recibe en el orden de la máquina de estados', () => {
    expect(availableActions(order('SUBMITTED', 'other'), 'me', true)).toEqual(['approve', 'cancel']);
    expect(availableActions(order('APPROVED', 'other'), 'me', true)).toEqual(['receive', 'cancel']);
  });

  it('los estados terminales no ofrecen operaciones', () => {
    expect(availableActions(order('RECEIVED'), 'me', true)).toEqual([]);
    expect(availableActions(order('CANCELLED'), 'me', true)).toEqual([]);
  });
});
