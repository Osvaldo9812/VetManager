export interface HealthResponse {
  readonly status: string;
}

export interface FieldError {
  readonly field: string | null;
  readonly code: string;
}

export interface ApiFailure {
  readonly status: number;
  readonly code: string;
  readonly message: string;
  readonly traceId?: string;
  readonly errors: readonly FieldError[];
}
