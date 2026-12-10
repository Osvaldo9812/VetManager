import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'vet-status-label',
  template: '<span [attr.data-tone]="tone()"><ng-content /></span>',
  styles: `
    span { display: inline-block; border-radius: 999px; padding: 4px 12px;
      background: #e2e8f0; color: #334155; font-size: .8125rem; font-weight: 650; }
    span[data-tone="success"] { background: var(--vet-success-bg); color: var(--vet-success-ink); }
    span[data-tone="error"] { background: var(--vet-error-bg); color: var(--vet-error-ink); }
    span[data-tone="info"] { background: var(--vet-info-bg); color: var(--vet-info-ink); }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StatusLabel {
  readonly tone = input<'neutral' | 'success' | 'error' | 'info'>('neutral');
}
