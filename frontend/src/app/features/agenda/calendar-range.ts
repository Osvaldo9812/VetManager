import { CalendarView } from '../../models/agenda';

function date(value: string): Date { return new Date(value + 'T00:00:00Z'); }
function iso(value: Date): string { return value.toISOString().slice(0, 10); }

export function addDays(value: string, amount: number): string {
  const target = date(value);
  target.setUTCDate(target.getUTCDate() + amount);
  return iso(target);
}

function monday(value: string): string {
  return addDays(value, -((date(value).getUTCDay() + 6) % 7));
}

export function range(value: string, view: CalendarView): { from: string; until: string; days: string[] } {
  const from = view === 'day' ? value : view === 'week' ? monday(value) : monday(value.slice(0, 7) + '-01');
  const length = view === 'day' ? 1 : view === 'week' ? 7 : 42;
  return { from, until: addDays(from, length), days: Array.from({ length }, (_, index) => addDays(from, index)) };
}

export function shift(value: string, view: CalendarView, direction: number): string {
  if (view !== 'month') return addDays(value, direction * (view === 'day' ? 1 : 7));
  const target = date(value.slice(0, 7) + '-01');
  target.setUTCMonth(target.getUTCMonth() + direction);
  return iso(target);
}
