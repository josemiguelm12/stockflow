import { ChartConfiguration } from 'chart.js';
import { ApprovalGroup, PermissionGroup, PermissionStatus } from '../../core/models/api.models';
import { STATUS_LABELS } from '../../shared/components/ui';

export const REPORT_STATUSES: PermissionStatus[] = ['PENDING', 'APPROVED', 'APPLIED', 'REJECTED'];
const COLORS: Record<PermissionStatus, string> = { PENDING: '#f59e0b', APPROVED: '#6366f1', APPLIED: '#16a34a', REJECTED: '#dc2626' };

export function periods(groups: { periodStart: string }[]): string[] {
  return [...new Set(groups.map((g) => g.periodStart))].sort();
}

const label = (period: string) => period.slice(0, 10);

export function permissionChart(groups: PermissionGroup[]): ChartConfiguration {
  const labels = periods(groups);
  return {
    type: 'bar',
    data: {
      labels: labels.map(label),
      datasets: REPORT_STATUSES.map((status) => ({
        label: STATUS_LABELS[status] ?? status,
        backgroundColor: COLORS[status],
        data: labels.map((p) => groups.find((g) => g.periodStart === p && g.status === status)?.count ?? 0),
      })),
    },
    options: { responsive: true, maintainAspectRatio: false, scales: { x: { stacked: true }, y: { stacked: true, beginAtZero: true, ticks: { precision: 0 } } } },
  };
}

export function approvalChart(groups: ApprovalGroup[]): ChartConfiguration {
  const sorted = [...groups].sort((a, b) => a.periodStart.localeCompare(b.periodStart));
  return {
    type: 'bar',
    data: {
      labels: sorted.map((g) => label(g.periodStart)),
      datasets: [
        { label: 'Mínimo (s)', backgroundColor: '#93c5fd', data: sorted.map((g) => g.minSeconds) },
        { label: 'Media (s)', backgroundColor: '#2563eb', data: sorted.map((g) => g.averageSeconds) },
        { label: 'Máximo (s)', backgroundColor: '#1e3a8a', data: sorted.map((g) => g.maxSeconds) },
      ],
    },
    options: { responsive: true, maintainAspectRatio: false, scales: { y: { beginAtZero: true } } },
  };
}

/** Media global ponderada por el número de aprobaciones de cada período. */
export function weightedAverage(groups: ApprovalGroup[]): number | null {
  const total = groups.reduce((sum, g) => sum + g.approvedCount, 0);
  return total === 0 ? null : groups.reduce((sum, g) => sum + g.averageSeconds * g.approvedCount, 0) / total;
}
