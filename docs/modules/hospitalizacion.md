# Fase 19 · Hospitalización

## Funcionamiento

El módulo **Hospitalización** reúne ingresos, disponibilidad de jaulas, pacientes internados, cuidados, evolución médica, altas e historial. Se abre desde el menú, una consulta o el expediente de una mascota.

Una hospitalización representa un episodio completo de ingreso y alta. Una estancia representa el período de ocupación de una jaula dentro de ese episodio. Si Luna cambia de jaula durante su internamiento, el episodio sigue siendo el mismo y conserva ambas estancias.

## Flujo de una clínica

1. Administración registra jaulas con código y descripción. Puede poner fuera de servicio una jaula libre. Una jaula ocupada requiere liberar su estancia antes de inhabilitarse.
2. El veterinario abre **Consultas → Hospitalización**, selecciona una consulta propia, una jaula disponible y el motivo. El servidor registra el instante de ingreso y al profesional responsable.
3. El panel muestra pacientes internados o altas, con filtro por mascota cuando se entra desde su expediente. La disponibilidad de jaulas se muestra por separado del listado clínico autorizado.
4. En el detalle, el equipo autorizado registra observaciones, signos vitales, alimentación y medicamentos. Cada entrada conserva hora del procedimiento, hora de registro y usuario responsable.
5. Si se necesita otra jaula, el veterinario registra el cambio. La estancia anterior se cierra y la nueva queda abierta en una misma transacción.
6. Para el alta, el veterinario completa condición de salida, resumen clínico e indicaciones al responsable. Puede indicar una fecha de seguimiento. Revisa los datos y confirma el alta. La operación cierra la estancia actual y libera la jaula.
7. El historial conserva el ingreso, las estancias, los cuidados y el alta. Una mascota puede volver a ingresarse después de finalizar el episodio anterior.

## Decisiones operativas

- Cada jaula representa una unidad de alojamiento individual. Una mascota tiene como máximo un internamiento activo. Estos límites permiten comprobar disponibilidad y evitar asignaciones simultáneas.
- El ingreso y el alta usan hora del servidor. El equipo puede registrar la hora real de un seguimiento entre el ingreso y el presente.
- El episodio se vincula a una consulta del veterinario responsable, que puede estar abierta o finalizada. La hospitalización conserva su propio ciclo de atención y alta.
- El veterinario responsable gestiona jaulas y alta. Los auxiliares con asignación vigente en `consulta_acceso` registran cuidados mientras el internamiento esté activo.
- Los pacientes con hospitalización activa deben completar el alta antes de archivarse en Mascotas.
- Las entradas clínicas se agregan al historial. Para aclarar una entrada, el equipo puede registrar una nueva evolución haciendo referencia al registro previo.

## Medicamentos, alimentación y evolución

La administración de medicamentos requiere una indicación de la versión vigente de una receta de la consulta vinculada. La pantalla presenta el medicamento, la dosis prescrita, la unidad, la vía, la frecuencia y la duración para revisión. La dosis realmente administrada se captura por separado y comienza vacía. Una diferencia con la dosis prescrita requiere una explicación.

El sistema conserva el enlace a la indicación histórica y copia medicamento, dosis administrada, unidad y vía al registro de administración. Una corrección posterior de la receta conserva la administración anterior. Las nuevas administraciones deben utilizar las indicaciones vigentes.

La alimentación registra alimento, cantidad consumida, unidad, tolerancia y observaciones. Se admite cantidad cero para documentar ausencia de consumo. El equipo introduce los datos del cuidado realizado.

La evolución registra observaciones obligatorias y signos vitales opcionales. El peso se incorpora también al historial de mediciones de la mascota con fecha, autor y contexto del internamiento. Los límites de captura de signos mantienen las validaciones técnicas del sistema y carecen de interpretación clínica automática.

## Modelo

~~~mermaid
erDiagram
    MASCOTA ||--o{ HOSPITALIZACION : tiene
    CONSULTA ||--o{ HOSPITALIZACION : origina
    VETERINARIO ||--o{ HOSPITALIZACION : supervisa
    HOSPITALIZACION ||--|{ HOSPITALIZACION_ESTANCIA : conserva
    JAULA ||--o{ HOSPITALIZACION_ESTANCIA : aloja
    HOSPITALIZACION ||--o{ HOSPITALIZACION_MONITORIZACION : documenta
    HOSPITALIZACION ||--o{ HOSPITALIZACION_ALIMENTACION : registra
    HOSPITALIZACION ||--o{ HOSPITALIZACION_MEDICACION : registra
    RECETA_INDICACION ||--o{ HOSPITALIZACION_MEDICACION : fundamenta
    HOSPITALIZACION ||--o| HOSPITALIZACION_ALTA : concluye
~~~

Las clases `Hospitalization`, `HospitalizationStay`, `HospitalizationMonitoring`, `Kennel`, `MedicationAdministration`, `FeedingRecord` y `DischargeRecord` representan estas vistas del dominio. El repositorio utiliza JDBC transaccional, como otros módulos clínicos existentes. Las claves foráneas mantienen los vínculos con usuarios, veterinarios, consultas e indicaciones de receta.

La clave compuesta entre hospitalización y consulta verifica que la mascota corresponda al episodio. Los índices de historial ordenan las estancias y seguimientos por fecha e identificador.

## Disponibilidad y transacciones

La base mantiene una columna generada que contiene el ID de jaula cuando una estancia está abierta y NULL después del cierre. Un índice único sobre ese valor impide dos ocupaciones activas de la misma jaula. Otro índice único mantiene una estancia actual por internamiento y un tercero impide dos hospitalizaciones activas de la misma mascota.

El ingreso bloquea la consulta, el paciente y la jaula antes de guardar. La disponibilidad se comprueba nuevamente dentro de la transacción. Las restricciones únicas siguen protegiendo los datos si dos solicitudes llegan juntas.

El traslado bloquea el internamiento y las jaulas implicadas en orden estable. Comprueba el destino antes de cerrar la estancia anterior. Si el destino está ocupado, la transacción conserva la asignación original.

Los cuidados y el alta bloquean el internamiento. Una solicitud que espera a que termine un alta vuelve a comprobar el estado y rechaza nuevos cuidados en el episodio cerrado. El alta, su registro clínico y la liberación de jaula se guardan juntos.

## Permisos y privacidad

| Permiso | Rol inicial | Uso |
| --- | --- | --- |
| `HOSPITALIZATION_READ` | Veterinario y auxiliar | Consulta pacientes propios o con asignación vigente. |
| `HOSPITALIZATION_WRITE` | Veterinario | Ingreso de pacientes propios, traslado y alta por el profesional responsable. |
| `HOSPITALIZATION_CARE` | Veterinario y auxiliar | Observaciones, mediciones, alimentación y administración según receta. |
| `HOSPITALIZATION_CONFIG` | Administración | Registro y disponibilidad operativa de jaulas. |

El auxiliar se limita a episodios activos asignados mediante la relación `consulta_acceso` existente. Esa relación conserva su gestión fuera de esta pantalla. El permiso de configuración muestra disponibilidad y datos físicos de jaulas. El listado clínico exige autorización independiente.

Cada seguimiento guarda `creado_por`, `creado_en` y `ocurrido_en`. Las estancias identifican a quien hizo la asignación y el alta identifica al profesional y al usuario que la registró. Las respuestas clínicas usan `Cache-Control: no-store`.

La interfaz muestra horas locales del navegador y envía UTC a la API. Las fechas de seguimiento de alta se validan según la zona de clínica configurada para Agenda.

## API

Base `/api/v1/hospitalizations`.

| Endpoint | Función |
| --- | --- |
| `GET /context` | Jaulas, disponibilidad, consultas propias elegibles y fecha de clínica. |
| `POST /kennels` | Registra una jaula. |
| `PUT /kennels/{id}/status` | Habilita o pone fuera de servicio una jaula libre. |
| `GET /?state=ACTIVE&page=0&pet=1` | Panel e historial, con filtros opcionales por paciente y estado ACTIVE, DISCHARGED o ALL. |
| `POST /` | Registra ingreso y primera estancia. |
| `GET /{id}` | Consulta estancia, cuidados, indicaciones vigentes y alta según permisos. |
| `PUT /{id}/kennel` | Transfiere el paciente a una jaula disponible. |
| `POST /{id}/monitoring` | Añade evolución y signos vitales. |
| `POST /{id}/feeding` | Añade alimentación. |
| `POST /{id}/medication` | Añade administración vinculada a receta. |
| `POST /{id}/discharge` | Registra alta completa y libera alojamiento. |

Los listados devuelven 20 elementos visibles y una fila adicional para detectar la página siguiente. Los errores principales son 401 sin sesión, 403 sin permiso de operación, 404 fuera de alcance, 422 por datos inválidos y 409 por ocupación, estado cerrado o receta desactualizada.

## Archivos

| Archivo | Responsabilidad |
| --- | --- |
| `V11__hospitalization.sql` | Tablas, claves, índices de ocupación y permisos iniciales. |
| `Hospitalization.java` | Vista del episodio con sus estancias, registros y permisos de acción. |
| `HospitalizationStay.java` | Intervalo de ocupación de jaula y responsable de asignación. |
| `HospitalizationMonitoring.java` | Signos, evolución y sellos de seguimiento. |
| `Kennel.java` | Identidad, descripción y disponibilidad de alojamiento. |
| `MedicationAdministration.java` | Dosis real y enlace a la indicación histórica. |
| `FeedingRecord.java` | Alimento, cantidad, unidad, tolerancia y responsable. |
| `DischargeRecord.java` | Condición, resumen, instrucciones, seguimiento y profesional de alta. |
| `HospitalizationDtos.java` | Entradas y validaciones REST, resúmenes, contexto e indicaciones. |
| `HospitalizationRepository.java` | Persistencia, alcance de lectura, bloqueos y consultas. |
| `HospitalizationService.java` | Reglas de ingreso, disponibilidad, cuidados, traslado y alta. |
| `HospitalizationController.java` | Endpoints, validación y respuestas privadas. |
| `SecurityConfig.java`, `RbacService.java` | Verificación de permisos y reserva de sus códigos. |
| `PetQueries.java`, `PetService.java` | Evitan archivar pacientes con internamiento activo. |
| `MedicalRepository.java` | Incorpora ingreso, evolución y alta a la línea de tiempo del expediente. |
| `HospitalizationIT.java` | Integración con MySQL para ocupación concurrente, traslado, cuidados y alta. |
| `frontend/src/app/services/hospitalization-api.ts` | Contratos y cliente HTTP. |
| `guards/hospitalization-guard.ts` | Control de acceso a la ruta. |
| `features/hospitalization/hospitalization.ts` | Panel, formularios y actualización de registros. |
| `features/hospitalization/hospitalization.html`, `hospitalization.scss` | Pantalla Material y distribución adaptable. |
| `app.routes.ts`, `layout/navigation.ts`, `layout/shell.ts` | Ruta y menú. |
| `features/consultations/consultations.ts`, `consultations.html` | Acceso desde consulta. |
| `features/medical/medical-record.ts`, `medical-record.html` | Acceso al historial y etiquetas de eventos hospitalarios. |
| `app.routes.spec.ts` | Verifica interfaz de cuidados del auxiliar y configuración de jaulas sin listado de pacientes. |

## Pruebas

Ejecuta `mvn.cmd -Pmysql-it verify` en backend con Java 21 y Docker. En frontend ejecuta `npm.cmd test` y `npm.cmd run build`.

La prueba de disponibilidad utiliza dos profesionales y pacientes diferentes que intentan ingresar en la misma jaula al mismo tiempo. Comprueba una admisión y un conflicto, el traslado rechazado a una jaula ocupada y la conservación de estancias. También comprueba el rechazo de dos internamientos activos para la misma mascota.

La prueba de cuidados registra evolución, peso, alimentación y administración por un auxiliar asignado. Verifica el rechazo de seguimientos anteriores al ingreso o futuros, la comprobación de receta vigente, la exigencia de datos para el alta, la liberación de jaula, el bloqueo de nuevas entradas después del alta y un nuevo ingreso de la misma mascota.

La verificación final pasó 16 pruebas unitarias y 18 de integración del backend sobre MySQL, además de 28 pruebas del frontend y la compilación de producción.
