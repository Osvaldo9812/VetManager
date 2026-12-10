# Agenda y calendario · Fase 14

**Agenda** tiene vistas diaria, semanal y mensual, filtro por veterinario y un panel de próximas citas. Semana empieza en lunes. Mes muestra 42 celdas para cubrir las semanas completas y permite abrir un día pulsando su fecha. Las vistas comparten los mismos datos y estados. La consulta de calendario usa un rango civil con fin exclusivo. Próximas citas muestra hasta 20 reservas vigentes a partir del momento actual.

## Preparar horarios y reservar

1. Desde **Usuarios y permisos**, asigna VETERINARIAN a una cuenta activa.
2. Con una cuenta que tenga AGENDA_CONFIG, abre **Agenda → Configurar horarios**, selecciona la cuenta y guarda al menos una franja semanal. El primer guardado habilita su perfil de veterinario. Agrega bloqueos para excepciones en fechas específicas. Si un cambio dejaría fuera una reserva vigente, la API pide reprogramar o cancelar la cita afectada antes.
3. Con una cuenta de recepción, abre **Agenda → Nueva cita**. Busca al responsable, selecciona una de sus mascotas activas, el veterinario, la fecha, el motivo y la duración. Consulta disponibilidad, selecciona una hora y guarda.
4. Abre la cita desde el calendario o Próximas citas para reprogramar, cambiar estado y consultar el historial.

El servidor usa la zona IANA de `VET_CLINIC_ZONE`. La configuración de referencia es `America/Mexico_City`. La interfaz envía fecha y hora civiles y el servidor las convierte a instantes UTC. Rechaza una hora inicial ambigua o inexistente por cambio de zona. [ZoneRules de Java 21](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/time/zone/ZoneRules.html)

## Cómo se decide la disponibilidad

La búsqueda ofrece inicios cada 15 minutos, con duraciones de 5 a 480 minutos. La cita completa debe caber en una franja semanal del mismo día y quedar fuera de bloqueos y reservas ocupadas. Una fecha pasada se rechaza al crear y reprogramar. Los intervalos son semiabiertos. Si una cita va de 09:00 a 09:30, otra puede empezar a las 09:30.

La búsqueda es informativa. Al guardar se bloquea en MySQL la fila del veterinario, se vuelve a comprobar el horario y se escribe la cita dentro de la transacción. Una reprogramación con cambio de veterinario bloquea los dos profesionales en orden de ID, excluye la propia cita de la comparación y valida el destino antes de cambiar la reserva. Dos solicitudes simultáneas para la misma franja producen una reserva y un conflicto. [Lecturas con bloqueo de InnoDB](https://dev.mysql.com/doc/refman/8.4/en/innodb-locking-reads.html)

## Estados e historial

- **PENDING** puede confirmarse, marcar llegada, cancelarse o marcar inasistencia.
- **CONFIRMED** puede marcar llegada, cancelarse o marcar inasistencia.
- **CHECKED_IN** puede pasar a atención en curso desde la hora prevista. La cancelación exige motivo y solo se permite mientras la atención no haya empezado.
- **IN_PROGRESS** puede pasar a **COMPLETED**. En esta fase se permite el cierre administrativo si aún no hay consulta vinculada. Una consulta vinculada abierta debe cerrarse primero.
- **COMPLETED**, **CANCELLED** y **NO_SHOW** son terminales. La inasistencia solo se registra desde el inicio. La reprogramación se permite en PENDING y CONFIRMED.

Cada alta, cambio de estado y reprogramación registra fecha, actor y estado o franja anterior y posterior. El motivo de reprogramación se conserva aparte del motivo de consulta. El módulo conserva las citas canceladas. V6 traduce los estados previos y vincula responsables históricos cuando se puede determinar el vínculo vigente al crear la cita.

## API y permisos

Todas las rutas empiezan con `/api/v1/appointments`.

| Operación | Ruta | Permiso |
| --- | --- | --- |
| Calendario y próximas | GET con from, until y vetId opcional. GET /upcoming. | AGENDA_READ |
| Catálogos y disponibilidad | GET /vets, /owners, /pets y /availability. | AGENDA_READ |
| Detalle e historial | GET /{id} | AGENDA_READ |
| Alta | POST | AGENDA_WRITE |
| Reprogramación | PUT /{id}/schedule | AGENDA_WRITE |
| Estado y cancelación | PUT /{id}/status | AGENDA_WRITE |
| Configurar horarios y bloqueos | GET /settings y GET o PUT /settings/{userId} | AGENDA_CONFIG |

V6 otorga lectura a recepción, veterinaria y auxiliares, escritura a recepción y configuración a ADMIN. Quien tenga solo configuración entra directamente a la pantalla de horarios. El calendario muestra motivos administrativos de la cita. Los datos del expediente conservan su propio control de acceso.

## Archivos

| Archivo | Función |
| --- | --- |
| `backend/src/main/resources/db/migration/V6__activate_appointment_calendar.sql` | Migra estados y crea horarios, bloqueos, eventos y permisos. |
| `backend/src/main/resources/application-mysql.yml` | Define la zona clínica configurable. |
| `backend/src/main/java/com/vetmanager/appointments/Appointment.java` | Entidad de citas vinculada a veterinario, mascota y responsable histórico. |
| `AppointmentRepository.java` | Persistencia y bloqueo de la cita. |
| `AppointmentQueries.java` | Calendario, próximas citas, catálogos, disponibilidad, configuración y eventos. |
| `AppointmentRules.java` | Conversión horaria, contención, solapamiento, estados y errores de dominio. |
| `AppointmentService.java` | Transacciones de reserva, reprogramación, estado y configuración. |
| `AppointmentController.java` | Endpoints, validación y Problem Details. |
| `AppointmentDtos.java` | Contratos de calendario, citas, disponibilidad, configuración e historial. |
| `appointments/package-info.java` | Describe el límite del módulo. |
| `backend/src/main/java/com/vetmanager/security/SecurityConfig.java` y `users/RbacService.java` | Aplican y reservan los permisos de agenda. |
| `backend/src/test/java/com/vetmanager/appointments/AppointmentRulesTest.java` | Prueba límites adyacentes, franja, hora ambigua y estados. |
| `backend/src/test/java/com/vetmanager/security/AuthenticationIT.java` | Prueba configuración, disponibilidad, reservas simultáneas, reprogramación, cancelación e historial en MySQL. |
| `frontend/src/app/models/agenda.ts` | Tipos de calendario, horarios y citas. |
| `frontend/src/app/services/agenda-api.ts` | Cliente HTTP del módulo. |
| `frontend/src/app/guards/agenda-guard.ts`, `app.routes.ts` y `layout/shell.ts` | Protegen rutas y muestran el destino según permisos. |
| `frontend/src/app/features/agenda/agenda.ts`, `agenda.html` y `agenda.scss` | Calendario, próximas citas, formulario, detalle y diseño adaptable. |
| `frontend/src/app/features/agenda/agenda-settings.ts` | Editor de horarios semanales y excepciones. |
| `frontend/src/app/features/agenda/calendar-range.ts` y `calendar-range.spec.ts` | Rangos civiles y pruebas de navegación semanal y mensual. |
| `frontend/src/app/app.routes.spec.ts` | Comprueba que la ruta abre el calendario. |
| `docs/modules/agenda.md` | Guía de uso, reglas y verificación. |

Ejecuta `mvn.cmd -Pmysql-it verify` en backend con Docker disponible. En frontend ejecuta `npm.cmd test` y `npm.cmd run build`.

La verificación de la fase pasó 15 pruebas unitarias y 13 de integración en el backend, además de 19 pruebas y la compilación de producción en el frontend. En Chrome, con Spring Boot y MySQL, se comprobó la configuración de horarios, las vistas del calendario, la reserva, la reprogramación, la cancelación y el historial. La vista mensual se comprobó a 320 px sin desbordamiento horizontal de la página.
