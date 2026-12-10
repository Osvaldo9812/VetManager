import { BirthPrecision, WeightInput } from '../../models/pet';

export function validMicrochip(value: string): boolean {
  return !value.trim() || /^[0-9]{15}$/.test(value.trim());
}

export function validBirth(value: string, precision: BirthPrecision, today = new Date()): boolean {
  if (precision === 'DESCONOCIDA') return !value;
  const date = new Date(value + 'T00:00:00Z');
  return /^\d{4}-\d{2}-\d{2}$/.test(value) && !Number.isNaN(date.valueOf())
    && date.toISOString().slice(0, 10) === value && value >= '1000-01-01'
    && value <= today.toISOString().slice(0, 10);
}

export function weightInput(kg: string, measuredAt: string, context: string): WeightInput | null {
  const date = new Date(measuredAt);
  if (!/^\d{1,5}(\.\d{1,3})?$/.test(kg.trim()) || Number(kg) <= 0 || !Number.isFinite(date.valueOf())
      || date.getTime() > Date.now() || !context.trim() || context.trim().length > 160) return null;
  return { kg: Number(kg), measuredAt: date.toISOString(), context: context.trim() };
}
