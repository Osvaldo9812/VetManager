# Fase 27 · Notificaciones y recordatorios

## Alcance y decisiones

Se añade una cola persistente de recordatorios por sucursal, bandeja interna real, correo SMTP con autorización explícita y un contrato preparado para WhatsApp Business. El centro del encabezado deja de presentar datos de demostración. No se han enviado mensajes reales ni configurado credenciales.

Un recordatorio comunica una fecha o una alerta registrada; no prescribe, recomienda dosis ni decide tratamientos. La fuente sigue siendo el módulo correspondiente. El sistema de notificaciones no modifica consultas, citas o aplicaciones para resolver una alerta.

**Outbox** significa guardar primero la intención de notificar en MySQL. Un trabajador procesa después esa intención, incluso si se reinicia el servidor. **Asíncrono** significa que esa tarea se realiza fuera de la petición de la pantalla. **Idempotencia** significa que volver a examinar el mismo evento no crea otro aviso para el mismo destinatario y canal.

## Fuentes de los siete tipos

| Tipo | Origen y condición | Destinatarios elegibles |
| --- | --- | --- |
| APPOINTMENT | Cita PENDING/CONFIRMED, futura, dentro de la anticipación configurada. | Veterinario responsable; propietario responsable actual si consiente canal externo. |
| VACCINE | Aplicación VACUNA con próxima fecha registrada, sin aplicación que ya la haya seguido. | Profesional responsable y propietario actual, según canal y consentimiento. |
| DEWORMING | Igual, para DESPARASITACION. | Profesional responsable y propietario actual. |
| FOLLOW_UP | Fecha explícita de seguimiento de una consulta, aún pendiente. | Veterinario de la consulta y propietario actual. |
| HOSPITALIZATION | Internamiento activo sin monitorización durante el umbral configurado. | Profesional responsable, con permisos vigentes. No se envía una supuesta actualización clínica al propietario. |
| LOW_STOCK | Disponible no vencido de un producto por debajo de su mínimo en la sede. | Personal de esa sede con INVENTORY_READ y NOTIFICATIONS_READ. |
| EXPIRY | Lotes con saldo positivo vencidos o que caducan dentro del horizonte. | Personal autorizado de inventario de la sede. |

Los profesionales requieren cuenta activa, acceso a sucursal, NOTIFICATIONS_READ y permiso del módulo: AGENDA_READ, PREVENTIVE_READ, CONSULTATION_WRITE o HOSPITALIZATION_READ. Las reglas de acceso clínico continúan aplicándose al abrir los módulos; los avisos no conceden acceso adicional.

La responsabilidad del propietario se consulta en `responsabilidad.vigente`; no se presupone una columna de propietario en mascota ni se avisa al propietario anterior tras una transferencia. El envío vuelve a comprobar quién es responsable.

### Tiempo y frecuencia

- Cada regla tiene anticipación/umbral de 1 a 525600 minutos. En citas/seguimientos es una ventana de anticipación; en prevención y caducidad se compara la fecha local alcanzada por ese horizonte; en hospitalización es tiempo sin monitorización.
- LOW_STOCK, EXPIRY y HOSPITALIZATION generan como máximo un aviso por origen, canal, destinatario y día local. El mismo problema puede producir una alerta al día siguiente.
- Vacunas/desparasitación tienen **fecha**, no una hora de cita. El texto reemplaza `{time}` por «sin hora programada». La hora interna utilizada para representar esa fecha no se presenta como una indicación clínica.
- Las marcas y tiempos de cola se guardan en UTC. Las plantillas usan la zona de la clínica. La pantalla de seguimiento identifica la zona del equipo para interpretar `datetime-local` antes de convertir a UTC.
- Una notificación vence al inicio de la cita/seguimiento; una preventiva al terminar el día de aplicación prevista; una alerta diaria al terminar el día de su generación. Un aviso vencido se omite, no se envía atrasado indefinidamente.
- El trabajador escanea cada 30 segundos cuando se habilita. Cada regla examina hasta 100 orígenes no generados por ciclo; cada ciclo intenta despachar hasta 50 trabajos. El siguiente ciclo continúa con los pendientes.

Ejemplo: la veterinaria registra próxima vacuna para el 20 de noviembre. Con dos días de anticipación se genera el recordatorio durante la ventana correspondiente, conservando esa fecha y sin inventar una hora. Si se registra la siguiente aplicación antes de enviar, el trabajo anterior se omite.

## Preferencias y consentimiento

Las preferencias se guardan por sucursal, tipo, canal y destinatario. El usuario administra su propia cuenta; NOTIFICATIONS_CONFIG permite gestionar las del propietario por su ID. No permite modificar la preferencia privada de otro empleado mediante ese endpoint.

Cada aviso interno incluye el identificador de origen y un enlace al módulo correspondiente; ese módulo valida nuevamente el acceso al dato clínico.

La bandeja interna está habilitada por defecto para destinatarios elegibles. Correo y WhatsApp están deshabilitados por defecto: se requiere opt-in explícito por tipo/canal y evidencia de consentimiento. Para un empleado se registra su dirección al configurar la preferencia; para un propietario se toma el contacto actual de su ficha. Para WhatsApp el operador confirma E.164 incluyendo código de país y debe coincidir con el teléfono registrado; no se infiere un código de país. Al cambiar el correo/teléfono del propietario, la coincidencia deja de ser válida hasta renovar consentimiento. La baja se comprueba antes de cada intento. La confirmación E.164 para WhatsApp debe incluir el código de país ya registrado: no se agrega un país automáticamente.

Las preferencias no se retroaplican como una campaña a eventos ya examinados sin destinatarios: el marcador impide que una alta posterior de consentimiento dispare recordatorios antiguos. Para una cita reprogramada se genera una nueva marca de origen y puede producirse un nuevo aviso. Una modificación de motivo sin cambiar la fecha no debe duplicarlo. Si cambia el responsable después de examinar el evento, se omite el aviso destinado al anterior; no se crea retrospectivamente una campaña para nuevos destinatarios por la misma fecha. Revisar/reprogramar el evento cuando la clínica requiera un nuevo aviso tras una reasignación.

Actualmente el consentimiento se registra por personal autorizado; no hay portal del propietario, doble opt-in ni enlace público de baja por correo. Las bajas recibidas por teléfono/correo deben registrarse en preferencias. La clínica debe aprobar ese procedimiento antes de habilitar correo real.

## Plantillas

Cada combinación sucursal/tipo/canal tiene regla y plantilla versionadas. Las reglas comienzan desactivadas. Se proporcionan textos iniciales genéricos; el administrador decide cuáles habilitar.

Se admiten exclusivamente `{clinic}`, `{date}` y `{time}`. No se ejecuta código, expresiones ni HTML. El renderizado sustituye los marcadores una sola vez y no vuelve a interpretar el nombre de la clínica como otra plantilla. El asunto no admite saltos de línea. Se valida el tamaño máximo después de expandir marcadores, incluida la frase para fechas sin hora.

La notificación guarda asunto, cuerpo y versión de plantilla al generarse. Cambiar la plantilla no altera silenciosamente un texto ya programado. La regla desactivada sí impide procesarlo. Evitar diagnósticos, resultados, alergias, fármacos o datos personales en los textos externos: las plantillas predeterminadas no los incluyen.

## Canales y autorización

### Interno

Se crea un único registro en estado CREATED, visible exclusivamente para su usuario y sucursal. Marcar leído conserva el registro. El contador es real, se actualiza cada 30 segundos, se limpia al cambiar de sede/cerrar sesión y descarta respuestas de una selección anterior. La interfaz indica fallo de carga sin reemplazarlo por datos ficticios.

### Correo

Se implementa SMTP mediante JavaMailSenderImpl, con dependencia `spring-boot-starter-mail` administrada por la misma versión Spring Boot 3.5.16. Utiliza autenticación, STARTTLS obligatorio, comprobación de identidad del certificado y timeouts finitos de conexión/lectura/escritura. No se activa debug del protocolo. No se hicieron conexiones SMTP de prueba a servicios reales.

Para enviar se requieren simultáneamente:

1. `VET_NOTIFICATIONS_EXTERNAL_ENABLED=true` en el servidor (por defecto false).
2. Configuración SMTP completa y válida (sin probarla automáticamente al iniciar).
3. Autorización de sucursal por NOTIFICATIONS_CONFIG, motivo y frase exacta **AUTORIZO ENVÍOS REALES POR CORREO**.
4. Regla activa para tipo/canal.
5. Consentimiento vigente y contacto válido del destinatario.
6. Origen vigente, permiso/acceso actuales y trabajo dentro de su vigencia.

La configuración de transporte nunca aparece en Angular ni se devuelve por REST. Un trabajo sin habilitación queda BLOCKED y no consume un intento de transporte. Al configurar correo no se envía automáticamente el backlog bloqueado: un administrador debe revisar y reanudar los trabajos aún vigentes.

ACCEPTED significa que SMTP aceptó el mensaje, **no que el buzón lo entregó ni que el propietario lo leyó**. Rebotes, quejas, seguimiento de entrega y conciliación automática con proveedor no están implementados.

### WhatsApp Business

Se prepara `WhatsAppBusinessPort` con destinatario E.164, nombre de plantilla aprobada, idioma, parámetros e identificador de aceptación del proveedor. `DisabledWhatsAppAdapter` no tiene cliente HTTP ni credenciales y rechaza envío. El trabajador siempre bloquea esos trabajos con WHATSAPP_NOT_IMPLEMENTED; nunca inventa un ID de Meta o un estado de entrega.

Antes de conectar un adaptador real se requieren una cuenta de empresa/número autorizados, secretos exclusivamente del servidor, versión de Graph API vigente, mapeo de plantillas aprobadas, consentimiento, autorización específica del canal y validación de firmas/eventos de webhooks. La plantilla local de texto no equivale a una plantilla aprobada por Meta. Esta preparación no activa WhatsApp.

## Cola, estados y reintentos

```mermaid
flowchart LR
 R[Reglas activas] --> O[Consultar orígenes vigentes]
 O --> D{Marca ya generada}
 D -->|No| Q[(Cola en MySQL)]
 D -->|Sí| X[No duplicar]
 Q --> C[Claim transaccional SKIP LOCKED]
 C --> V{Origen, acceso y preferencias}
 V -->|No| S[SKIPPED]
 V -->|Falta configuración| B[BLOCKED]
 V -->|Válido| P[PROCESSING]
 P --> I[CREATED interno]
 P --> E[SMTP fuera de la transacción]
 E --> A[ACCEPTED]
 E --> T[RETRY seguro]
 E --> U[UNKNOWN sin reenvío]
 T --> F[FAILED al tercer intento]
```

| Estado | Significado |
| --- | --- |
| QUEUED | Programado y pendiente de su instante de procesamiento. |
| PROCESSING | Un trabajador tiene una reserva con UUID de bloqueo. |
| CREATED | Creado en la bandeja interna; puede estar leído o sin leer. |
| ACCEPTED | Aceptado por SMTP; no afirma entrega. |
| RETRY | Fallo conocido previo a aceptación; espera backoff. |
| BLOCKED | Canal no implementado o falta configuración/autorización; requiere revisión/reanudación. |
| FAILED | Fallo definitivo o agotamiento de tres intentos. |
| UNKNOWN | No se puede establecer si el transporte aceptó el mensaje. No admite retry automático ni manual. |
| SKIPPED | Opt-out, contacto cambiado, origen cambiado, pérdida de acceso, sucursal inactiva o vencimiento. |
| CANCELLED | Cancelación administrativa auditada. |

Backoff: 60 segundos después del primer fallo seguro y 300 después del segundo; máximo tres intentos totales. Reanudar manualmente no reinicia el contador. Un rechazo de autenticación/formato es definitivo. Una conexión rechazada antes de aceptación puede reintentarse; un error SMTP ambiguo se trata conservadoramente como UNKNOWN. No se promete entrega exactamente una vez con SMTP.

Las reservas expiran a los cinco minutos. Una reserva externa abandonada pasa a UNKNOWN para evitar duplicados tras una caída. Una interna puede reintentarse sin crear otra fila. El UUID de reserva se compara al finalizar para que un trabajador antiguo no sobrescriba la decisión de otro.

Se comprueba el consentimiento/origen nuevamente antes de I/O externo. Una baja concurrente después de iniciarse una operación de red no puede retirar un mensaje ya aceptado; debe explicarse en el procedimiento operativo.

## Datos, trazabilidad y permisos

```mermaid
erDiagram
 sucursal ||--o{ notificacion_regla : configura
 sucursal ||--o| notificacion_autorizacion : autoriza
 usuario ||--o{ notificacion_preferencia : decide
 propietario ||--o{ notificacion_preferencia : consiente
 consulta ||--o{ notificacion_seguimiento : programa
 notificacion_generada ||--o{ notificacion : evita_duplicados
 notificacion ||--o{ notificacion_intento : registra
 sucursal ||--o{ notificacion_auditoria : conserva
```

La relación de notificacion_generada con notificacion es lógica por sucursal/tipo/canal/origen/marca; no es una FK de IDs. Los orígenes son polimórficos por tipo, por lo que se validan en consultas del servicio. Las relaciones con usuario, propietario, sucursal y consulta sí tienen FKs. Cada trabajo tiene exactamente un destinatario (usuario o propietario), comprobado por CHECK.

| Permiso | Uso |
| --- | --- |
| NOTIFICATIONS_READ | Propia bandeja, contador, lectura y preferencias de la cuenta. Roles iniciales reciben este permiso. |
| NOTIFICATIONS_CONFIG | Reglas/plantillas, autorización de correo y consentimiento de propietarios. ADMIN inicialmente. |
| NOTIFICATIONS_MANAGE | Historial, intentos, reanudar/cancelar y solicitar ciclo asíncrono. ADMIN inicialmente. |
| NOTIFICATIONS_FOLLOW_UP | Programar/completar seguimientos de consultas propias; ADMIN puede administrarlos en su sede. VETERINARIAN y ADMIN inicialmente. |

Los permisos se validan por endpoint en Spring Security. La pertenencia a sucursal se valida con el filtro de Fase 26. El trabajador resuelve acceso de nuevo; no usa un JWT de usuario almacenado ni depende del ThreadLocal de una petición anterior. Usa branch explícito en generación/procesamiento. Solo procesa sedes activas.

Historial administrativo e intentos no muestran direcciones de correo ni teléfonos. Se registran códigos seguros de error; no se persiste el texto bruto de excepciones SMTP, contraseñas o tokens. Preferencias y autorización tienen responsable, fecha y evidencia; cambios, cancelaciones, reanudaciones y solicitud manual de ciclo generan auditoría. No existe borrado físico de notificaciones por API.

## Archivos nuevos y responsabilidad

Todos los archivos Java siguientes están en `backend/src/main/java/com/vetmanager/notifications/`:

| Archivo | Función |
| --- | --- |
| NotificationModels.java | Enumeraciones de tipos/canales, DTOs validados y contratos de regla, preferencia, fuente, trabajo y aviso. |
| NotificationError.java | Error de negocio con estado HTTP; mensajes sin secretos. |
| NotificationTemplates.java | Validación de marcadores, renderizado de texto plano en zona horaria y títulos iniciales. |
| NotificationRepository.java | Acceso JDBC a reglas, fuentes, contactos, permisos y cola. Consulta relaciones reales de propietario y profesional. Expone operaciones SQL a servicio/trabajador mediante método, compatible con proxy de repositorio. |
| NotificationService.java | Casos de uso de configuración, consentimiento, bandeja, historial, auditoría y seguimientos. Control de versión de reglas y reintentos administrativos. |
| NotificationController.java | Contrato REST, validación de entrada, respuestas no-store, ProblemDetail y 429 cuando la cola asíncrona está ocupada. |
| NotificationWorker.java | Generación idempotente, reserva SKIP LOCKED, revalidación, despacho, límites, recuperación de reservas y clasificación de errores. |
| NotificationEmailSender.java | Puerto de transporte sustituible y clasificación segura de fallo/reintento/incertidumbre. |
| SmtpNotificationSender.java | Adaptador SMTP real, configurado solo en servidor; sin prueba de red al iniciar. |
| NotificationConfiguration.java | Executor propio de un hilo con una tarea en espera, apagado controlado y @EnableAsync. Evita crear hilos sin límite. |
| WhatsAppBusinessPort.java | Contrato de extensión para plantillas y aceptación de proveedor. |
| DisabledWhatsAppAdapter.java | Adaptador seguro sin HTTP que rechaza envío; no simula integración. |

`backend/src/main/resources/db/migration/V19__notifications_and_reminders.sql` añade ocho tablas: reglas, autorización, preferencias, seguimientos, marcadores de generación, trabajos, intentos y auditoría. PK/UNIQUE deduplican eventos y destinatarios; índices soportan cola, bandeja y seguimiento por fecha. Añade permisos y asignaciones iniciales sin modificar V1–V18 ni borrar datos.

Archivos frontend en `frontend/src/app/`:

| Archivo | Función |
| --- | --- |
| services/notification-api.ts | Interfaces TypeScript y llamadas REST tipadas; no incluye credenciales. |
| core/notification-store.ts | Contador reactivo, carga y descarte de respuestas antiguas al cambiar de sucursal/sesión. |
| guards/notification-guard.ts | Ruta autorizada con identidad actual; no sustituye seguridad backend. |
| features/notifications/notifications.ts | Orquesta bandeja, preferencias, configuración, historial, intentos y seguimientos. |
| features/notifications/notifications.html | Formularios Material, estados claros, texto de autorización explícita y tabla accesible. |
| features/notifications/notifications.scss | Distribución adaptable, contraste del diseño y desplazamiento local de tablas. |
| core/notification-store.spec.ts | Prueba que una respuesta de una sede/sesión anterior no repueble el contador. |
| features/notifications/notifications.spec.ts | Pruebas de bandeja real, permisos, error de configuración, baja por tipo/canal y ausencia de activaciones implícitas. |

Archivos existentes modificados:

| Archivo | Cambio |
| --- | --- |
| backend/pom.xml | Añade starter-mail compatible con la versión administrada de Spring Boot. |
| backend/.../security/SecurityConfig.java | Reglas de autorización de cada endpoint de notificaciones. |
| backend/.../users/RbacService.java | Protege los nuevos permisos del sistema frente a cambios incompatibles. |
| backend/src/main/resources/application-mysql.yml | Variables de entorno con trabajador/canal externo desactivados por defecto. |
| frontend/.../layout/notification-center.ts | Reemplaza avisos de demostración por bandeja personal real y marcar leído. |
| frontend/.../layout/shell.ts y shell.html | Campana con contador real, refresco periódico y menú según permiso. |
| frontend/.../layout/navigation.ts | Enlace al centro de notificaciones. |
| frontend/.../app.routes.ts | Carga diferida del módulo con guard. |
| frontend/.../app.routes.spec.ts | Aísla el contador en las pruebas de navegación existentes. |
| frontend/.../services/auth-service.ts | Limpia el contador al cerrar/terminar sesión. |
| backend/README.md y frontend/README.md | Enlaces a alcance/configuración de esta fase. |

Pruebas Java: `backend/src/test/java/com/vetmanager/notifications/NotificationTemplatesTest.java` comprueba marcadores, hora local, inyección de cabecera, ausencia de interpretación recursiva y WhatsApp desactivado. `NotificationIT.java` prueba MySQL/Flyway, siete orígenes, idempotencia, cambios de origen/consentimiento, inbox privado, transporte bloqueado, tres intentos, incertidumbre, reserva abandonada y competencia de trabajadores. El correo de estas pruebas es un doble en memoria; no usa SMTP real.

## Decisiones pendientes y límites

- Revisar textos, anticipación, umbrales hospitalarios y destinatarios con la clínica. No activar todas las reglas sin revisar carga de trabajo y consentimiento.
- No hay push del navegador, app móvil, bandeja del propietario, envío masivo, interpretación clínica o avisos de emergencia garantizados.
- Si el sistema estuvo apagado hasta después de la cita/fecha prevista, omite avisos vencidos; no realiza campañas retroactivas.
- Reglas desactivadas no generan; trabajos ya generados se omiten al procesarse si se desactiva su regla. No se regeneran silenciosamente al reactivarla.
- Definir retención/archivo de trabajos, intentos y marcadores; no se eliminan automáticamente en esta fase.
- La cola comparte MySQL. Con gran volumen, medir consultas, fanout de destinatarios y uso del scheduler antes de añadir más trabajadores o un broker. La cola del executor es acotada, pero MySQL puede acumular trabajo pendiente.
- El scheduler existente y el fiscal comparten infraestructura de Spring; los ciclos deben vigilarse para evitar retrasos. No se ha definido un SLA de entrega.
- El correo real necesita validación con un buzón de pruebas autorizado, remitente/dominio, certificados y procedimiento de bajas. No se ha realizado esa activación.
- WhatsApp requiere implementación/validación posterior y autorización específica; su contrato desactivado no afirma cumplir una integración productiva.

Configuración y verificación: [guía Fase 27](../setup/notificaciones.md). No se inicia la Fase 28.

## Fuentes técnicas revisadas

[Spring Boot: envío de correo](https://docs.spring.io/spring-boot/reference/io/email.html) documenta JavaMailSender, starter y necesidad de timeouts finitos. [Política oficial de WhatsApp Business](https://business.whatsapp.com/policy/preview?lang=es_LA) exige respetar bajas y establece el uso de plantillas aprobadas para iniciar conversaciones. Revisadas el 5 de noviembre de 2026. Las condiciones de Meta deben revisarse nuevamente al conectar un proveedor real; no se han incorporado precios ni versiones de Graph API como constantes.
