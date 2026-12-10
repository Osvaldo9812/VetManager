import { range, shift } from './calendar-range';

describe('Intervalos civiles del calendario', () => {
  it('empieza la semana en lunes y usa un límite final exclusivo', () => {
    expect(range('2026-11-04', 'week')).toMatchObject({ from: '2026-11-02', until: '2026-11-09' });
    expect(range('2026-11-04', 'day').days).toEqual(['2026-11-04']);
  });
  it('presenta 42 celdas y cambia de mes sin saltar fechas', () => {
    const result = range('2026-11-30', 'month');
    expect(result.days).toHaveLength(42);
    expect(result.days[0]).toBe('2026-10-26');
    expect(shift('2026-01-31', 'month', 1)).toBe('2026-02-01');
  });
});
