export interface ManagedUser {
  readonly id: string;
  readonly login: string;
  readonly name: string;
  readonly active: boolean;
  readonly roleIds: readonly string[];
}

export interface UserPage {
  readonly items: readonly ManagedUser[];
  readonly hasNext: boolean;
}

export interface CatalogEntry {
  readonly id: string;
  readonly code: string;
  readonly reserved: boolean;
}

export interface ManagedRole extends CatalogEntry {
  readonly fixedPermissions: boolean;
  readonly permissionIds: readonly string[];
}

export interface AccountInput {
  readonly login: string;
  readonly name: string;
  readonly password?: string;
}

export const RBAC_READ = ['USERS_READ', 'ROLES_READ', 'PERMISSIONS_READ'] as const;
