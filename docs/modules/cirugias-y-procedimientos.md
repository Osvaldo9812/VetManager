# Fase 20 · Cirugías y procedimientos

## Flujo de atención

El módulo **Cirugías** permite programar un episodio desde una consulta propia, registrar la evaluación preoperatoria, incorporar el consentimiento y asignar equipo. Durante el procedimiento se documentan anestesia y reporte, y después se agregan seguimientos posoperatorios.

Por ejemplo, para Luna, el cirujano selecciona su consulta, escribe el procedimiento previsto y establece fecha y duración. Antes de iniciar registra su evaluación y el documento de consentimiento. Cada profesional deja sus anotaciones identificadas con fecha clínica y fecha de registro.

1. En **Consultas → Programar cirugía**, selecciona paciente y episodio, escribe el procedimiento y establece una fecha futura y duración de 1 a 1440 minutos.
2. El responsable puede reprogramar indicando motivo. El servidor comprueba conflictos con otras cirugías programadas o en curso del mismo responsable.
3. Registra una evaluación preoperatoria y marca si es favorable para iniciar según criterio profesional. Adjunta el consentimiento firmado, indicando firmante y fecha de firma.
4. Asigna integrantes clínicos y su función. El responsable principal conserva la gestión de programación, equipo y estado. Los miembros asignados acceden al episodio según sus permisos.
5. Cuando llegue la hora programada, pulsa **Iniciar cirugía**. La API exige evaluación favorable y consentimiento registrado.
6. El veterinario registra protocolo y observaciones anestésicas, técnica realizada, hallazgos, complicaciones o ausencia de ellas y resultado. El botón **Completar cirugía** se habilita al existir reporte y el servidor comprueba esa condición nuevamente.
7. El equipo autorizado agrega seguimiento posoperatorio. Si se necesita corregir el reporte, introduce otra anotación con motivo. Las versiones anteriores permanecen en la historia quirúrgica.

## Estados y decisiones de flujo

~~~mermaid
stateDiagram-v2
    [*] --> SCHEDULED
    SCHEDULED --> IN_PROGRESS: Hora alcanzada, evaluación favorable y consentimiento
    SCHEDULED --> CANCELLED: Motivo documentado
    IN_PROGRESS --> COMPLETED: Reporte quirúrgico registrado
    IN_PROGRESS --> CANCELLED: Motivo documentado
    COMPLETED --> COMPLETED: Corrección auditada o seguimiento
    CANCELLED --> CANCELLED: Seguimiento si existió inicio real
~~~

Los estados representan programación, atención en curso, procedimiento completado y cancelación. El resultado clínico se documenta en el reporte. Una cirugía suspendida después de iniciar conserva sus anotaciones y permite seguimiento de recuperación.

La evaluación y el consentimiento como requisitos de inicio son decisiones operativas de esta fase. El responsable confirma la valoración clínica y revisa el documento incorporado. El sistema conserva el archivo y los datos de firma introducidos.

La comprobación de disponibilidad considera los episodios quirúrgicos del responsable. La coordinación con agenda de citas, quirófanos y disponibilidad simultánea de todos los integrantes queda como decisión de integración posterior. La asignación actual al equipo describe funciones y acceso al episodio.

## Registro de cada etapa

| Clase | Datos y uso |
| --- | --- |
| `SurgicalProcedure` | Vista completa del episodio, permisos de acción, equipo, documentos e historia. |
| `SurgerySchedule` | Inicio y fin programados. La duración se utiliza para calcular el fin de la reserva. |
| `PreoperativeAssessment` | Fecha clínica, valoración, condición favorable y motivo de actualización cuando corresponde. |
| `AnesthesiaRecord` | Fecha, protocolo registrado por el veterinario y observaciones de monitorización. |
| `SurgicalTeamMember` | Usuario, función, autor y fecha de asignación y revocación. |
| `SurgeryReport` | Fecha, técnica realizada, hallazgos, complicaciones, resultado y motivo de corrección. |
| `PostoperativeRecord` | Fecha, evolución y plan de seguimiento. |
| `ConsentDocument` | Archivo, firmante, fecha de firma, usuario que registró y sello de registro. |

La anestesia y el reporte son textos clínicos introducidos por profesionales autorizados. La pantalla recoge sus decisiones y observaciones. Las anotaciones anestésicas se admiten durante la cirugía y los seguimientos posoperatorios después de su inicio real, incluso cuando el episodio ya se completó o se suspendió.

## Modelo y trazabilidad

~~~mermaid
erDiagram
    CONSULTA ||--o{ CIRUGIA : origina
    MASCOTA ||--o{ CIRUGIA : recibe
    VETERINARIO ||--o{ CIRUGIA : dirige
    CIRUGIA ||--o{ CIRUGIA_EQUIPO : asigna
    USUARIO ||--o{ CIRUGIA_EQUIPO : participa
    CIRUGIA ||--|{ CIRUGIA_EVENTO : conserva
    USUARIO ||--o{ CIRUGIA_EVENTO : registra
    CIRUGIA ||--o{ CIRUGIA_DOCUMENTO : protege
~~~

La tabla `cirugia` conserva el estado actual, la programación y una versión de concurrencia. La clave foránea compuesta mantiene la correspondencia entre consulta y mascota. El responsable se deriva del profesional autenticado y de la consulta seleccionada.

Las valoraciones, anestesia, reportes y seguimientos se guardan en `cirugia_evento`, identificados por tipo y con datos JSON estructurados por sus contratos Java. El evento conserva responsable, fecha clínica y fecha de registro. Este diseño permite representar las etapas solicitadas como anotaciones inmutables y conservar actualizaciones sucesivas.

Las reprogramaciones guardan horario anterior, horario nuevo y motivo. Los cambios de estado guardan origen, destino y motivo cuando corresponde. Cada escritura incrementa la versión del episodio. Las operaciones sobre programación, equipo y estado exigen esa versión para rechazar acciones basadas en una vista obsoleta.

Una evaluación preoperatoria posterior requiere motivo de actualización. Un reporte posterior requiere motivo de corrección. El original sigue visible y el contenido nuevo se agrega como otra entrada. La regla de completar verifica la existencia de un reporte dentro de la misma transacción que registra el estado.

La asignación de equipo conserva sus filas históricas. La revocación registra autor, fecha y motivo y bloquea el acceso que provenía de esa asignación. Una nueva asignación crea otra fila.

El expediente médico incorpora eventos quirúrgicos en su línea de tiempo. El enlace desde el expediente abre el historial filtrado por mascota. Los pacientes con episodios programados o en curso deben cerrar o cancelar el episodio antes de archivarse.

## Permisos

| Permiso | Rol inicial | Uso |
| --- | --- | --- |
| `SURGERY_READ` | Veterinario y auxiliar | Lectura de episodios propios, del equipo o autorizados en la consulta. |
| `SURGERY_WRITE` | Veterinario | Programación propia y documentación profesional de episodios accesibles. |
| `SURGERY_CARE` | Veterinario y auxiliar | Seguimiento posoperatorio y registro de documentos en episodios autorizados. |

La programación, el estado y el equipo los gestiona el responsable principal activo. Otros veterinarios autorizados pueden registrar evaluación, anestesia y reporte. El auxiliar puede incorporar documentos y registrar seguimiento, y la API reserva las etapas profesionales al veterinario.

La asignación al equipo concede acceso al episodio quirúrgico y sus documentos. La autorización general al expediente mantiene sus reglas previas. Una autorización independiente y vigente en `consulta_acceso` también puede conceder lectura del episodio.

## Documentos protegidos

Los consentimientos y adjuntos se almacenan en `cirugia_documento` con claves hacia su episodio y usuario. El consentimiento exige firmante y fecha de firma, y se incorpora antes del inicio. Los documentos clínicos generales pueden agregarse también durante el seguimiento de una cirugía completada.

La validación compartida permite PDF, PNG y JPEG de hasta 2 MiB, verifica nombre, extensión y firma binaria. La firma binaria identifica el formato. Un escaneo antimalware requerirá integración de infraestructura.

Cada descarga vuelve a comprobar sesión, permiso y alcance. Las respuestas utilizan `no-store`, contenido binario y `Content-Disposition: attachment` con `nosniff`. Los archivos carecen de rutas públicas. El historial conserva los documentos y sus metadatos.

## Fechas, concurrencia y errores

Los formularios reciben hora local del navegador y envían UTC. La base conserva UTC y la interfaz muestra horas locales. Las anotaciones deben estar en pasado o presente. Anestesia, reporte y seguimiento deben ser posteriores al inicio real.

La programación bloquea al veterinario para serializar reservas. La consulta de conflictos usa intervalos que permiten reservas contiguas. Las modificaciones y anotaciones bloquean el episodio. Una solicitud con versión obsoleta recibe 409, y una escritura que falla revierte el cambio completo.

Los errores incluyen 401 sin sesión, 403 sin autorización profesional, 404 para episodios o documentos fuera de alcance, 409 para conflictos de estado o programación y 422 para datos incompletos.

## API

Base `/api/v1/surgeries`.

| Endpoint | Función |
| --- | --- |
| `GET /context` | Consultas propias y directorio clínico para asignación. |
| `GET /?pet=1&state=SCHEDULED&page=0` | Programación e historial autorizado. Paciente y estado son opcionales. |
| `POST /` | Programa paciente, procedimiento, fecha y duración. |
| `GET /{id}` | Episodio, equipo, documentos e historia. |
| `PUT /{id}/schedule` | Reprograma con versión y motivo. |
| `PUT /{id}/status` | Inicia, completa o cancela con validaciones. |
| `POST /{id}/team` | Asigna usuario y función con versión. |
| `PUT /{id}/team/{member}/revoke` | Revoca una asignación con motivo y versión. |
| `POST /{id}/preoperative` | Agrega evaluación. |
| `POST /{id}/anesthesia` | Agrega registro anestésico. |
| `POST /{id}/reports` | Agrega reporte o corrección auditada. |
| `POST /{id}/postoperative` | Agrega seguimiento. |
| `POST /{id}/documents` | Recibe archivo multipart y categoría ATTACHMENT o CONSENT. |
| `GET /{id}/documents/{document}` | Descarga protegida del documento del episodio. |

Los listados mantienen la paginación usada en los módulos clínicos, con 20 filas visibles y una adicional para detectar la siguiente página.

## Archivos

| Archivo | Responsabilidad |
| --- | --- |
| `V12__surgical_procedures.sql` | Episodio, equipo, eventos, documentos, índices y permisos. |
| `surgery/SurgicalProcedure.java` | Vista integral del episodio. |
| `SurgerySchedule.java`, `PreoperativeAssessment.java`, `AnesthesiaRecord.java`, `SurgeryReport.java`, `PostoperativeRecord.java` | Datos y validaciones de las etapas clínicas. |
| `SurgicalTeamMember.java`, `ConsentDocument.java` | Vistas de equipo y consentimientos. |
| `SurgeryDtos.java` | Contexto, entradas de programación, transiciones, eventos y documentos. |
| `SurgeryRepository.java` | Persistencia JDBC, alcance, bloqueos y eventos. |
| `SurgeryService.java` | Estados, requisitos, conflictos, trazabilidad y protección documental. |
| `SurgeryController.java` | API, validación y descargas. |
| `common/files/ClinicalDocuments.java` | Valida documentos para expediente y cirugía. |
| `MedicalService.java`, `MedicalAttachment.java` | Reutilizan la validación compartida de adjuntos. |
| `MedicalRepository.java` | Agrega los eventos quirúrgicos al expediente. |
| `SecurityConfig.java`, `RbacService.java` | Autorización y reserva de permisos. |
| `PetQueries.java`, `PetService.java` | Protegen el archivo de pacientes con cirugía pendiente o en curso. |
| `SurgeryIT.java` | Pruebas MySQL de programación, estados, reporte, equipo y documentos. |
| `frontend/src/app/services/surgery-api.ts` | Contratos y cliente HTTP. |
| `guards/surgery-guard.ts` | Acceso a la ruta por permiso. |
| `features/surgery/surgery.ts` | Coordinación de formularios y episodios. |
| `features/surgery/surgery.html`, `surgery.scss` | Pantalla Material y estilo compartido con el módulo hospitalario. |
| `app.routes.ts`, `layout/navigation.ts`, `layout/shell.ts` | Ruta y menú de Cirugías. |
| `features/consultations/consultations.ts`, `consultations.html` | Acceso desde una consulta. |
| `features/medical/medical-record.ts`, `medical-record.html` | Historial quirúrgico y etiquetas en la línea de tiempo. |
| `app.routes.spec.ts` | Verifica el cierre deshabilitado sin reporte y los controles del auxiliar. |

## Pruebas

Ejecuta `mvn.cmd -Pmysql-it verify` con Java 21 y Docker en backend. En frontend ejecuta `npm.cmd test` y `npm.cmd run build`.

La integración comprueba programación concurrente del responsable, conflictos y reprogramación auditada, evaluación y consentimiento como requisitos, rechazo de completar sin reporte, registro de anestesia, corrección del reporte, seguimiento del auxiliar, cancelación y revocación de acceso a documentos. Los tests previos de adjuntos verifican también la validación compartida del expediente.

La verificación final pasó 16 pruebas unitarias y 20 de integración del backend sobre MySQL, además de 30 pruebas del frontend y la compilación de producción.
