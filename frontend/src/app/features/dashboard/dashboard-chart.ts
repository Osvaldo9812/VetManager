import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

@Component({
  selector: 'vet-dashboard-chart',
  template: `
    <ul class="plot" [class.horizontal]="horizontal()">
      @for (point of points(); track point.label) {
        <li>
          <span class="point-label">{{ point.label }}</span>
          <span class="track" aria-hidden="true">
            <span class="bar" [style.--fill]="point.value / maximum() * 100 + '%'"></span>
          </span>
          <strong>{{ point.value }}</strong>
        </li>
      }
    </ul>
  `,
  styles: `
    ul { list-style: none; margin: 0; padding: 0; }
    .plot:not(.horizontal) { display: grid; grid-auto-flow: column; grid-auto-columns: minmax(0, 1fr); gap: 8px; }
    li { min-width: 0; display: grid; gap: 4px; align-items: center; font-size: .8125rem; }
    .plot:not(.horizontal) li { justify-items: center; grid-template-rows: 20px 92px 20px; }
    .plot:not(.horizontal) strong { grid-row: 1; }
    .plot:not(.horizontal) .point-label { grid-row: 3; }
    .track { background: var(--vet-canvas); border-radius: 8px; overflow: hidden; }
    .plot:not(.horizontal) .track { grid-row: 2; width: min(100%, 32px); height: 100%; display: flex; align-items: end; }
    .bar { display: block; background: var(--vet-brand); border-radius: inherit; }
    .plot:not(.horizontal) .bar { width: 100%; height: var(--fill); }
    .horizontal { display: grid; gap: 12px; }
    .horizontal li { grid-template-columns: 6rem minmax(0, 1fr) 2ch; gap: 8px; }
    .horizontal .track { height: 8px; }
    .horizontal .bar { width: var(--fill); height: 100%; }
    .point-label { color: var(--vet-muted); }
    strong { font-variant-numeric: tabular-nums; }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DashboardChart {
  readonly points = input.required<readonly { label: string; value: number }[]>();
  readonly horizontal = input(false);
  protected readonly maximum = computed(() => Math.max(1, ...this.points().map(point => point.value)));
}
