export type AppointmentStatus = 'PENDING' | 'CONFIRMED' | 'CHECKED_IN' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED' | 'NO_SHOW';
export type CalendarView = 'day' | 'week' | 'month';
export interface AgendaOption { readonly id: string; readonly name: string }
export interface AppointmentRow {
  readonly id: string; readonly petId: string; readonly pet: string; readonly owner: string | null;
  readonly vetId: string; readonly vet: string; readonly start: string; readonly end: string;
  readonly date: string; readonly time: string; readonly duration: number; readonly reason: string;
  readonly status: AppointmentStatus; readonly updatedBy: string | null;
}
export interface CalendarData { readonly zone: string; readonly today: string; readonly appointments: readonly AppointmentRow[] }
export interface AppointmentSnapshot { readonly vetId: string; readonly start: string; readonly end: string; readonly status: AppointmentStatus }
export interface AppointmentDetail {
  readonly appointment: AppointmentRow;
  readonly history: readonly { id: string; type: string; actor: string | null; changedAt: string; reason: string | null;
    before: AppointmentSnapshot | null; after: AppointmentSnapshot }[];
}
export interface Slot { readonly vetId: string; readonly date: string; readonly time: string; readonly duration: number }
export interface ScheduleWindow { readonly day: number; readonly start: string; readonly end: string }
export interface ScheduleBlock { readonly date: string; readonly start: string; readonly end: string; readonly reason: string }
export interface VetSchedule { readonly zone: string; readonly user: AgendaOption; readonly windows: readonly ScheduleWindow[]; readonly blocks: readonly ScheduleBlock[] }
export const appointmentLabels: Record<AppointmentStatus, string> = {
  PENDING: 'Pendiente', CONFIRMED: 'Confirmada', CHECKED_IN: 'Llegó', IN_PROGRESS: 'En curso',
  COMPLETED: 'Completada', CANCELLED: 'Cancelada', NO_SHOW: 'Inasistencia',
};
