import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { EmptyState } from '../../shared/empty-state';

@Component({
  imports: [EmptyState, MatButtonModule, RouterLink],
  template: `
    <h1>{{ title() }}</h1>
    <vet-empty-state [message]="message()">
      <a mat-button routerLink="/inicio">Volver al inicio</a>
    </vet-empty-state>
  `,
  styles: `h1 { margin-bottom: var(--vet-space-4); } a { margin-top: var(--vet-space-3); }`,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Placeholder {
  readonly title = input.required<string>();
  readonly message = input.required<string>();
}
