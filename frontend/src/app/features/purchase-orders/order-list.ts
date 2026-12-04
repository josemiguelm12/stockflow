import { Component, inject, signal } from '@angular/core';
import { FormControl, Validators } from '@angular/forms';
import { PageEvent } from '@angular/material/paginator';
import { Router } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { OrderStatus, Page, PurchaseOrder } from '../../core/models/api.models';
import { OrdersService } from '../../core/services/orders.service';
import { PermissionsService } from '../../core/services/permissions.service';
import { UiService } from '../../core/services/ui.service';
import { PAGE_IMPORTS } from '../page-imports';

const UUID = /^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$/;

@Component({
  selector: 'app-order-list',
  imports: [...PAGE_IMPORTS],
  template: `
    <app-page-header title="Órdenes de compra" [subtitle]="auth.isAdmin() ? 'Todas las órdenes' : 'Sus órdenes'" />
    @if (granted() === false) {
      <p class="alert warn">No tiene el permiso para crear órdenes: el servidor rechazará la creación. <a routerLink="/permissions">Solicitar permiso</a></p>
    }
    <mat-card class="pad">
      <h2>Nueva orden</h2>
      <div class="filters">
        <mat-form-field class="grow" subscriptSizing="dynamic">
          <mat-label>Identificador del proveedor (UUID, opcional)</mat-label>
          <input matInput [formControl]="supplier" data-testid="supplier" />
          <mat-error>Debe ser un UUID.</mat-error>
        </mat-form-field>
        <button mat-stroked-button type="button" (click)="generate()">Generar</button>
        <button mat-flat-button (click)="create()" [disabled]="busy()" data-testid="create-order"><mat-icon>add</mat-icon>Crear orden</button>
      </div>
      <small class="muted">Sin proveedor la orden se crea como borrador, pero no podrá enviarse.</small>
    </mat-card>
    <mat-card>
      <div class="filters">
        <mat-form-field subscriptSizing="dynamic">
          <mat-label>Estado</mat-label>
          <mat-select [(ngModel)]="status" (selectionChange)="page = 0; load()">
            <mat-option value="">Todos</mat-option>
            <mat-option value="DRAFT">Borrador</mat-option>
            <mat-option value="SUBMITTED">Enviada</mat-option>
            <mat-option value="APPROVED">Aprobada</mat-option>
            <mat-option value="RECEIVED">Recibida</mat-option>
            <mat-option value="CANCELLED">Cancelada</mat-option>
          </mat-select>
        </mat-form-field>
      </div>
      @if (loading()) {
        <mat-progress-bar mode="indeterminate" />
      }
      @if (data()?.items?.length) {
        <div class="table-wrap">
          <table class="data">
            <thead><tr><th>Orden</th><th>Estado</th><th>Proveedor</th><th>Creada</th><th></th></tr></thead>
            <tbody>
              @for (order of data()?.items; track order.id) {
                <tr>
                  <td><small>{{ order.id }}</small>@if (!order.ownerId) {<small class="muted block">Histórica sin propietario</small>}</td>
                  <td><app-status [value]="order.status" /></td>
                  <td><small>{{ order.supplierId ?? 'Sin proveedor' }}</small></td>
                  <td>{{ order.createdAt | date: 'short' }}</td>
                  <td><a mat-stroked-button [routerLink]="['/purchase-orders', order.id]">Ver detalle</a></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      } @else if (!loading()) {
        <app-empty-state message="No hay órdenes para mostrar." icon="shopping_cart" />
      }
      <mat-paginator [length]="data()?.totalElements ?? 0" [pageIndex]="page" [pageSize]="size" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
    </mat-card>
  `,
})
export class OrderListPage {
  readonly auth = inject(AuthService);
  private readonly orders = inject(OrdersService);
  private readonly ui = inject(UiService);
  private readonly router = inject(Router);
  readonly data = signal<Page<PurchaseOrder> | null>(null);
  readonly loading = signal(false);
  readonly busy = signal(false);
  readonly granted = signal<boolean | null>(null);
  readonly supplier = new FormControl('', { nonNullable: true, validators: Validators.pattern(UUID) });
  status: OrderStatus | '' = '';
  page = 0;
  size = 10;

  constructor() {
    inject(PermissionsService).hasOrderPermission().subscribe({ next: (value) => this.granted.set(value), error: () => this.granted.set(null) });
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.orders.list(this.page, this.size, this.status).subscribe({
      next: (page) => {
        this.data.set(page);
        this.loading.set(false);
      },
      error: (e: unknown) => {
        this.loading.set(false);
        this.ui.error(e);
      },
    });
  }

  onPage(event: PageEvent): void {
    this.page = event.pageIndex;
    this.size = event.pageSize;
    this.load();
  }

  generate(): void {
    this.supplier.setValue(crypto.randomUUID());
  }

  create(): void {
    if (this.supplier.invalid) {
      this.supplier.markAsTouched();
      return;
    }
    this.busy.set(true);
    this.orders.create(this.supplier.value || null).subscribe({
      next: ({ id }) => {
        this.ui.success('Orden creada en borrador.');
        void this.router.navigate(['/purchase-orders', id]);
      },
      error: (e: unknown) => {
        this.busy.set(false);
        this.ui.error(e, { 403: 'Rechazado: necesita el permiso aprobado para crear órdenes.' });
      },
    });
  }
}
