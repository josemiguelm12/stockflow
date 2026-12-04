/** El backend filtra por [desde, hasta) en UTC; la interfaz pide una fecha final inclusiva. */
const DATE = /^\d{4}-\d{2}-\d{2}$/;

export function nextDay(date: string): string {
  if (!DATE.test(date)) {
    throw new Error('Fecha inválida');
  }
  const value = new Date(`${date}T00:00:00Z`);
  value.setUTCDate(value.getUTCDate() + 1);
  return value.toISOString().slice(0, 10);
}

export interface DateRange { desde?: string; hasta?: string; }

/** Convierte las fechas elegidas (ambas inclusivas) en los parámetros del backend. */
export function toQueryRange(from: string | null | undefined, to: string | null | undefined): DateRange {
  const range: DateRange = {};
  if (from) {
    range.desde = from;
  }
  if (to) {
    range.hasta = nextDay(to);
  }
  return range;
}

export function rangeError(from: string | null | undefined, to: string | null | undefined, maxDays?: number): string | null {
  if (!from || !to) {
    return null;
  }
  if (from > to) {
    return 'La fecha inicial no puede ser posterior a la final.';
  }
  if (maxDays !== undefined) {
    const days = (Date.parse(`${nextDay(to)}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / 86_400_000;
    if (days > maxDays) {
      return `El rango máximo es de ${maxDays} días.`;
    }
  }
  return null;
}
