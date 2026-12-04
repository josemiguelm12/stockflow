import { Component, computed, inject, signal } from '@angular/core';
import { FormBuilder } from '@angular/forms';
import { ApprovalGroup, Granularity, PermissionGroup, Report } from '../../core/models/api.models';
import { errorMessage } from '../../core/services/api-error';
import { rangeError, toQueryRange } from '../../core/services/dates';
import { ReportsService } from '../../core/services/reports.service';
import { ChartView } from '../../shared/components/chart';
import { PAGE_IMPORTS } from '../page-imports';
import { REPORT_STATUSES, approvalChart, permissionChart, weightedAverage } from './report-charts';

@Component({
  selector: 'app-reports',
  imports: [...PAGE_IMPORTS, ChartView],
  template: `
    <app-page-header title="Reportes" [subtitle]="scopeText()" />
    <mat-card class="pad">
      <form class="filters" [formGroup]="form" (ngSubmit)="load()">
        <mat-form-field subscriptSizing="dynamic"><mat-label>Desde</mat-label><input matInput type="date" formControlName="from" data-testid="from" /></mat-form-field>
        <mat-form-field subscriptSizing="dynamic"><mat-label>Hasta (incluido)</mat-label><input matInput type="date" formControlName="to" data-testid="to" /></mat-form-field>
        <mat-form-field subscriptSizing="dynamic">
          <mat-label>Agrupar por</mat-label>
          <mat-select formControlName="granularity">
            <mat-option value="DAY">Día</mat-option><mat-option value="WEEK">Semana</mat-option><mat-option value="MONTH">Mes</mat-option>
          </mat-select>
        </mat-form-field>
        <button mat-flat-button type="submit">Consultar</button>
      </form>
      <small class="muted">Fechas en UTC. Sin fechas se consultan los últimos 30 días. Máximo 366 días.</small>
      @if (error()) {
        <p class="alert error" role="alert">{{ error() }}</p>
      }
    </mat-card>

    <mat-card class="pad" data-testid="permission-report">
      <h2>Solicitudes de permisos por estado</h2>
      @if (permission(); as report) {
        <p class="muted">Intervalo: {{ report.from }} — {{ report.to }} (fin excluido)</p>
        <div class="metrics">
          @for (total of totals(); track total.status) {
            <div class="metric"><span><app-status [value]="total.status" /></span><strong>{{ total.count }}</strong></div>
          }
        </div>
        @if (report.groups.length) {
          <app-chart [config]="permissionConfig()" label="Solicitudes por período y estado" />
          <div class="table-wrap">
            <table class="data">
              <thead><tr><th>Período</th><th>Estado</th><th>Cantidad</th></tr></thead>
              <tbody>
                @for (g of report.groups; track g.periodStart + g.status) {
                  <tr><td>{{ g.periodStart.slice(0, 10) }}</td><td><app-status [value]="g.status" /></td><td>{{ g.count }}</td></tr>
                }
              </tbody>
            </table>
          </div>
        } @else {
          <app-empty-state message="Sin solicitudes en el intervalo." icon="bar_chart" />
        }
      }
    </mat-card>

    <mat-card class="pad" data-testid="approval-report">
      <h2>Eficiencia de aprobación de órdenes</h2>
      @if (approval(); as report) {
        <div class="metrics">
          <div class="metric"><span>Órdenes aprobadas</span><strong>{{ approvedTotal() }}</strong></div>
          <div class="metric"><span>Media ponderada (segundos)</span><strong>{{ average() === null ? '—' : (average() | number: '1.0-2') }}</strong></div>
        </div>
        @if (report.groups.length) {
          <app-chart [config]="approvalConfig()" label="Tiempo de aprobación por período" />
          <div class="table-wrap">
            <table class="data">
              <thead><tr><th>Período</th><th>Aprobadas</th><th>Media (s)</th><th>Mínimo (s)</th><th>Máximo (s)</th></tr></thead>
              <tbody>
                @for (g of report.groups; track g.periodStart) {
                  <tr><td>{{ g.periodStart.slice(0, 10) }}</td><td>{{ g.approvedCount }}</td><td>{{ g.averageSeconds | number: '1.0-2' }}</td><td>{{ g.minSeconds | number: '1.0-2' }}</td><td>{{ g.maxSeconds | number: '1.0-2' }}</td></tr>
                }
              </tbody>
            </table>
          </div>
        } @else {
          <app-empty-state message="Sin órdenes aprobadas en el intervalo." icon="timer" />
        }
      }
    </mat-card>
  `,
})
export class ReportsPage {
  private readonly service = inject(ReportsService);
  readonly form = inject(FormBuilder).nonNullable.group({ from: '', to: '', granularity: 'DAY' as Granularity });
  readonly permission = signal<Report<PermissionGroup> | null>(null);
  readonly approval = signal<Report<ApprovalGroup> | null>(null);
  readonly error = signal('');
  readonly scopeText = computed(() => {
    const scope = this.permission()?.scope;
    return scope === 'GLOBAL' ? 'Alcance global' : scope === 'OWN' ? 'Solo sus datos' : '';
  });
  readonly totals = computed(() =>
    REPORT_STATUSES.map((status) => ({
      status,
      count: (this.permission()?.groups ?? []).filter((g) => g.status === status).reduce((sum, g) => sum + g.count, 0),
    })),
  );
  readonly permissionConfig = computed(() => permissionChart(this.permission()?.groups ?? []));
  readonly approvalConfig = computed(() => approvalChart(this.approval()?.groups ?? []));
  readonly approvedTotal = computed(() => (this.approval()?.groups ?? []).reduce((sum, g) => sum + g.approvedCount, 0));
  readonly average = computed(() => weightedAverage(this.approval()?.groups ?? []));

  constructor() {
    this.load();
  }

  load(): void {
    const { from, to, granularity } = this.form.getRawValue();
    const invalid = rangeError(from, to, 366);
    this.error.set(invalid ?? '');
    if (invalid) {
      return;
    }
    const range = toQueryRange(from, to);
    const fail = (e: unknown) => this.error.set(errorMessage(e, { 400: 'Rango no válido (máximo 366 días).' }));
    this.permission.set(null);
    this.approval.set(null);
    this.service.permissionRequests(range, granularity).subscribe({ next: (r) => this.permission.set(r), error: fail });
    this.service.approvalEfficiency(range, granularity).subscribe({ next: (r) => this.approval.set(r), error: fail });
  }
}
