export const statistics = [
  { label: 'Citas del día', value: 18, detail: 'Todos los estados de la jornada', icon: 'calendar' },
  { label: 'Refuerzos pendientes', value: 5, detail: 'Con fecha de seguimiento alcanzada', icon: 'paw' },
  { label: 'Productos bajo mínimo', value: 3, detail: 'Según existencias utilizables', icon: 'box' },
] as const;

export const weeklyAppointments = [
  { label: 'Lun', value: 12 }, { label: 'Mar', value: 16 }, { label: 'Mié', value: 18 },
  { label: 'Jue', value: 14 }, { label: 'Vie', value: 20 }, { label: 'Sáb', value: 8 },
] as const;

export const appointmentStates = [
  { label: 'Confirmada', value: 8 }, { label: 'Programada', value: 5 },
  { label: 'Llegó', value: 3 }, { label: 'Atendida', value: 2 },
] as const;

interface DemoAppointment {
  readonly time: string;
  readonly reference: string;
  readonly reason: string;
  readonly professional: string;
  readonly state: 'Confirmada' | 'Programada';
}

export const upcomingAppointments: readonly DemoAppointment[] = [
  { time: '10:00', reference: 'Ejemplo 01', reason: 'Consulta general', professional: 'Profesional A', state: 'Confirmada' },
  { time: '10:30', reference: 'Ejemplo 02', reason: 'Control preventivo', professional: 'Profesional B', state: 'Programada' },
  { time: '11:00', reference: 'Ejemplo 03', reason: 'Seguimiento', professional: 'Profesional A', state: 'Confirmada' },
];

export const recentActivity = [
  { time: '09:40', title: 'Cita confirmada', detail: 'La cita de las 10:00 quedó confirmada.', icon: 'calendar' },
  { time: '09:15', title: 'Seguimiento preventivo', detail: 'Un refuerzo alcanzó su fecha programada.', icon: 'paw' },
  { time: '08:50', title: 'Alerta de existencias', detail: 'Un producto alcanzó el nivel de stock bajo.', icon: 'box' },
] as const;
