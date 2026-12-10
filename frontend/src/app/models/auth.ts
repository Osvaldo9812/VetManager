export interface AuthUser {
  readonly id: string;
  readonly name: string;
  readonly roles: readonly string[];
  readonly permissions: readonly string[];
}

export interface AccessGrant {
  readonly accessToken: string;
  readonly expiresAt: string;
  readonly user: AuthUser;
}
