export interface PetOption { readonly id: string; readonly name: string }
export type PetSex = 'MALE' | 'FEMALE' | 'UNKNOWN';
export type BirthPrecision = 'EXACTA' | 'ESTIMADA' | 'DESCONOCIDA';
export type PetState = 'ACTIVE' | 'ARCHIVED' | 'ALL';
export interface PetSummary {
  readonly id: string;
  readonly code: string;
  readonly name: string;
  readonly species: PetOption;
  readonly owner: PetOption | null;
  readonly active: boolean;
}
export interface PetPage {
  readonly items: readonly PetSummary[];
  readonly total: number;
  readonly page: number;
  readonly size: number;
}
export interface WeightInput { readonly kg: number; readonly measuredAt: string; readonly context: string }
export interface PetWeight extends WeightInput { readonly id: string }
export interface ClinicalInput { readonly allergies: string | null; readonly chronicConditions: string | null }
export interface PetClinical extends ClinicalInput {
  readonly consultations: readonly { id: string; createdAt: string; closedAt: string | null; reason: string }[];
  readonly vaccines: readonly { id: string; appliedAt: string; product: string; batch: string; nextDate: string | null }[];
}
export interface PetDetail {
  readonly pet: PetSummary;
  readonly breed: PetOption | null;
  readonly sex: PetSex;
  readonly birthDate: string | null;
  readonly birthPrecision: BirthPrecision;
  readonly age: { years: number; months: number; days: number } | null;
  readonly color: string | null;
  readonly microchip: string | null;
  readonly sterilized: boolean | null;
  readonly notes: string | null;
  readonly photo: boolean;
  readonly canEditClinical: boolean;
  readonly canMeasure: boolean;
  readonly clinical: PetClinical | null;
  readonly weights: readonly PetWeight[];
}
export interface PetInput {
  readonly name: string;
  readonly speciesId: string;
  readonly breedId: string | null;
  readonly sex: PetSex;
  readonly birthDate: string | null;
  readonly birthPrecision: BirthPrecision;
  readonly color: string;
  readonly microchip: string;
  readonly sterilized: boolean | null;
  readonly notes: string;
  readonly ownerId: string;
  readonly initialWeight: WeightInput | null;
}
export const sexLabels: Record<PetSex, string> = { MALE: 'Macho', FEMALE: 'Hembra', UNKNOWN: 'Sin determinar' };
