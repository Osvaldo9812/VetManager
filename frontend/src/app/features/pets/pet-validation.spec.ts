import { validBirth, validMicrochip, weightInput } from './pet-validation';

describe('Validaciones de la ficha de mascota', () => {
  it('valida fechas exactas y desconocidas', () => {
    const today = new Date('2026-11-04T00:00:00Z');
    expect(validBirth('2025-01-31', 'EXACTA', today)).toBe(true);
    expect(validBirth('2025-02-30', 'ESTIMADA', today)).toBe(false);
    expect(validBirth('', 'DESCONOCIDA', today)).toBe(true);
  });

  it('requiere microchip de 15 dígitos y contexto del peso', () => {
    expect(validMicrochip('000123456789012')).toBe(true);
    expect(validMicrochip('00012345678901x')).toBe(false);
    expect(weightInput('4.250', '2025-01-01T12:00', 'Registro')?.kg).toBe(4.25);
    expect(weightInput('4.250', '2025-01-01T12:00', '')).toBeNull();
  });
});
