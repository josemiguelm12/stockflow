import { describe, expect, it } from 'vitest';
import { nextDay, rangeError, toQueryRange } from './dates';

describe('conversión de fechas', () => {
  it('convierte la fecha final inclusiva en el límite exclusivo', () => {
    expect(toQueryRange('2026-03-05', '2026-03-05')).toEqual({ desde: '2026-03-05', hasta: '2026-03-06' });
  });

  it('cruza fin de mes, de año y año bisiesto', () => {
    expect(nextDay('2026-01-31')).toBe('2026-02-01');
    expect(nextDay('2026-12-31')).toBe('2027-01-01');
    expect(nextDay('2028-02-28')).toBe('2028-02-29');
    expect(nextDay('2026-02-28')).toBe('2026-03-01');
  });

  it('omite los extremos vacíos', () => {
    expect(toQueryRange('', null)).toEqual({});
    expect(toQueryRange('2026-03-01', '')).toEqual({ desde: '2026-03-01' });
  });

  it('rechaza rangos invertidos o mayores que el máximo', () => {
    expect(rangeError('2026-03-02', '2026-03-01')).not.toBeNull();
    expect(rangeError('2026-01-01', '2027-01-01', 366)).toBeNull();
    expect(rangeError('2026-01-01', '2027-01-02', 366)).not.toBeNull();
    expect(() => nextDay('ayer')).toThrow();
  });
});
