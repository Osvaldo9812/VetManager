import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatCardModule } from '@angular/material/card';

@Component({
  selector: 'vet-empty-state',
  imports: [MatCardModule],
  template: `
    <mat-card appearance="outlined">
      <mat-card-content>
        <p>{{ message() }}</p>
        <ng-content />
      </mat-card-content>
    </mat-card>
  `,
  styles: `mat-card { border-color: var(--vet-border); border-radius: var(--vet-radius); }`,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EmptyState {
  readonly message = input.required<string>();
}
