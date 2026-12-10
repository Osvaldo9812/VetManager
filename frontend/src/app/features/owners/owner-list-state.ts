import { effect, inject, Injectable, signal } from '@angular/core';
import { OwnerFilters } from '../../models/owner';
import { AuthService } from '../../services/auth-service';

export const initialOwnerFilters: OwnerFilters = {
  q: '', state: 'ACTIVE', registeredFrom: '', registeredTo: '', page: 0,
};

@Injectable({ providedIn: 'root' })
export class OwnerListState {
  private readonly auth = inject(AuthService);
  private readonly state = signal(initialOwnerFilters);
  private account = this.auth.user()?.id;
  readonly filters = this.state.asReadonly();

  constructor() {
    effect(() => {
      const id = this.auth.user()?.id;
      if (id !== this.account) {
        this.account = id;
        this.state.set(initialOwnerFilters);
      }
    });
  }

  set(filters: OwnerFilters): void {
    this.state.set(filters);
  }
}
