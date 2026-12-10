import { AsyncPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatTableModule } from '@angular/material/table';
import { RouterLink } from '@angular/router';
import { catchError, map, of, startWith, Subject, switchMap } from 'rxjs';
import { StatusLabel } from '../../shared/status-label';
import { HealthService } from '../../services/health-service';
import { DashboardChart } from './dashboard-chart';
import { appointmentStates, recentActivity, statistics, upcomingAppointments, weeklyAppointments } from './dashboard-demo';

@Component({
  imports: [AsyncPipe, MatButtonModule, MatCardModule, MatTableModule, RouterLink, StatusLabel, DashboardChart],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Dashboard {
  readonly statistics = statistics;
  readonly weeklyAppointments = weeklyAppointments;
  readonly appointmentStates = appointmentStates;
  readonly upcomingAppointments = upcomingAppointments;
  readonly recentActivity = recentActivity;
  readonly columns = ['time', 'reference', 'visit', 'state'];

  private readonly healthService = inject(HealthService);
  private readonly refresh = new Subject<void>();

  readonly state$ = this.refresh.pipe(
    startWith(undefined),
    switchMap(() => this.healthService.check().pipe(
      map(response => response?.status === 'UP' ? 'up' as const : 'unavailable' as const),
      startWith('loading' as const),
      catchError(() => of('unavailable' as const)),
    )),
  );

  retry(): void {
    this.refresh.next();
  }
}
