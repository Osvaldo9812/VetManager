export type OwnerState = 'ACTIVE' | 'ARCHIVED' | 'ALL';

export interface OwnerSummary {
  readonly id: string;
  readonly firstName: string;
  readonly lastName: string;
  readonly phone: string | null;
  readonly email: string | null;
  readonly registeredAt: string;
  readonly active: boolean;
}

export interface PetLink {
  readonly id: string;
  readonly petId: string;
  readonly code: string;
  readonly name: string;
  readonly species: string;
  readonly from: string;
  readonly until: string | null;
}

export interface OwnerDetail {
  readonly owner: OwnerSummary;
  readonly address: string | null;
  readonly emergencyName: string | null;
  readonly emergencyPhone: string | null;
  readonly archivedAt: string | null;
  readonly pets: readonly PetLink[];
}

export interface OwnerInput {
  readonly firstName: string;
  readonly lastName: string;
  readonly phone: string;
  readonly email: string;
  readonly address: string;
  readonly emergencyName: string;
  readonly emergencyPhone: string;
  readonly confirmDuplicate: boolean;
}

export interface OwnerFilters {
  readonly q: string;
  readonly state: OwnerState;
  readonly registeredFrom: string;
  readonly registeredTo: string;
  readonly page: number;
}

export interface OwnerPage {
  readonly items: readonly OwnerSummary[];
  readonly total: number;
  readonly page: number;
  readonly size: number;
}
