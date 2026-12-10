# Configuración y verificación · Fase 27

## Estado inicial seguro

La migración V19 no activa reglas ni correo. Los valores por defecto son:

| Variable de servidor | Valor inicial | Propósito |
| --- | --- | --- |
| VET_NOTIFICATIONS_WORKER_ENABLED | false | Habilitar el ciclo automático; no afecta la posibilidad de solicitar un ciclo manual autorizado. |
| VET_NOTIFICATIONS_EXTERNAL_ENABLED | false | Interruptor general del correo externo. |
| VET_SMTP_HOST | vacío | Servidor SMTP con STARTTLS. |
| VET_SMTP_PORT | 587 | Puerto SMTP/STARTTLS; esta implementación no usa SMTP SSL implícito del puerto 465. |
| VET_SMTP_USER | vacío | Usuario SMTP. |
| VET_SMTP_PASSWORD | vacío | Secreto exclusivamente del servidor. |
| VET_SMTP_FROM | vacío | Remitente autorizado por el proveedor. |
| VET_CLINIC_ZONE | America/Mexico_City | Zona de la clínica usada también en agenda. |

No se deben incluir secretos en Git, archivos Angular, capturas, motivos de auditoría o comandos compartidos. Inyectarlos desde el entorno/gestor de secretos del despliegue. No se han agregado valores reales en esta fase.

## Activar únicamente notificaciones internas

1. Aplicar V19 mediante Flyway en un entorno respaldado, como las migraciones anteriores. Iniciar sesión nuevamente para obtener los permisos nuevos.
2. Seleccionar la sucursal. Abrir **Notificaciones → Reglas y plantillas**, revisar texto/anticipación y activar solamente los canales INTERNAL necesarios.
3. Comprobar que el profesional responsable tiene cuenta activa, acceso a sede y permisos del módulo; para inventario, INVENTORY_READ.
4. Solicitar un ciclo desde el centro administrativo y actualizar bandeja/historial. Esa solicitud encola trabajo asíncrono; no significa que todos los avisos estén creados al recibir el HTTP 202.
5. Tras comprobar los resultados, se puede configurar el ciclo automático. Mantener el envío externo en false.

Ejemplo para el proceso backend en PowerShell (requiere volver a iniciarlo para que lea las variables):

```powershell
$env:VET_NOTIFICATIONS_WORKER_ENABLED='true'
$env:VET_NOTIFICATIONS_EXTERNAL_ENABLED='false'
```

Estas líneas son instrucciones para el administrador, no fueron ejecutadas contra un backend operativo como parte del trabajo.

## Antes de autorizar correo real

1. Revisar remitente, dominio, autenticación SMTP, STARTTLS/certificados y política de bajas con el proveedor y responsable de la clínica.
2. Probar primero con un servidor/buzón de pruebas **expresamente autorizado**, destinatarios controlados y plantillas genéricas. No utilizar listas reales como prueba.
3. Configurar los secretos exclusivamente en servidor. La pantalla solo muestra si está configurado, no si se conectó correctamente ni las credenciales.
4. Obtener consentimiento por tipo/canal. Para propietarios se toma el correo actual de la ficha; si cambia hay que renovar consentimiento. Para empleados se configura la propia dirección.
5. El administrador de la sucursal registra motivo y escribe **AUTORIZO ENVÍOS REALES POR CORREO**. Esa autorización de aplicación debe corresponder a una autorización organizativa real.
6. Solo después de autorización/configuración, el administrador del servidor podrá activar VET_NOTIFICATIONS_EXTERNAL_ENABLED. Esta fase lo conserva desactivado por defecto.
7. Revisar trabajos BLOCKED antes de reanudarlos individualmente. No hay un botón de reenvío masivo ni un barrido automático del backlog.

El correo requiere estos controles conjuntamente. Una preferencia habilitada o una regla activa por sí solas no envían. El simulador usado en pruebas solo está en src/test; no hay un modo productivo que finja aceptación SMTP.

Para WhatsApp se exige que el operador confirme un número E.164 que coincida con el teléfono de la ficha incluyendo código de país; no se deduce el país de un número local. El adaptador sigue desactivado incluso si se guardan preferencias válidas. Conectar Meta requiere una implementación y autorización posteriores.

## API para desarrollo

Todas las rutas empiezan por /api/v1/notifications y requieren sesión JWT, permisos y sucursal autorizada mediante X-Branch-Id.

| Método/ruta | Operación |
| --- | --- |
| GET /context | Tipos/canales, zona y capacidades; reglas/autorización solo para configuración. |
| GET /inbox?page=0 | Últimos 26 registros para paginar de 25 en 25, solo del usuario actual. |
| GET /unread-count | Conteo real de internos sin leer. |
| POST /{id}/read | Marca propio aviso interno como leído. |
| GET /preferences | Preferencias propias de la sede. |
| PUT /preferences/{type}/{channel} | Propio opt-in/opt-out con evidencia. |
| GET/PUT /owners/{owner}/preferences[/{type}/{channel}] | Consentimiento de propietario con NOTIFICATIONS_CONFIG. |
| PUT /rules/{type}/{channel} | Texto, anticipación, activa, expectedVersion y reason. |
| PUT /email-authorization | authorized, reason y confirmation explícita al activar. |
| GET /history?page=0&state=BLOCKED | Historial administrativo de la sede. |
| GET /{id}/attempts | Códigos/resultados de intentos, sin direcciones ni secretos. |
| POST /{id}/retry | Reanudar BLOCKED/RETRY vigente, con reason, sin reiniciar contador. |
| POST /{id}/cancel | Cancelar trabajo no enviado o incierto, con reason. No retira un correo aceptado. |
| POST /run | Solicita ciclo asíncrono, auditado; puede responder 429 si está ocupado. |
| GET/POST /follow-ups | Listar/programar seguimientos de consultas a cargo del profesional. |
| POST /follow-ups/{id}/complete | Completar con responsable y auditoría; no modifica historia de la consulta. |

Ejemplo de regla de cita interna (JSON de referencia, no ejecutado en una clínica real):

```json
{
  "enabled": true,
  "leadMinutes": 1440,
  "subject": "Cita próxima",
  "body": "{clinic}: recordatorio para {date} {time}. Confirme los detalles en agenda.",
  "expectedVersion": 0,
  "reason": "Regla revisada por el responsable de recepción"
}
```

Versiones obsoletas → 409; validación → 422; sin sesión → 401; sin permiso/sede → 403; aviso de otro usuario → 404. No persistir JWTs, correos o contraseñas en ejemplos de consola o logs.

## Pruebas ejecutadas y verificación

Resultados finales del 5 de noviembre de 2026:

- Backend: **28 unitarias y 53 de integración**, sin fallos en las verificaciones finales por grupo (81 casos distintos).
- Frontend: **53 pruebas**, 15 archivos, sin fallos.
- Build Angular: **correcto**, con advertencia de tamaño inicial de 647.30 kB frente al presupuesto de aviso de 600 kB; no se amplió el presupuesto para ocultarlo.

La ejecución completa verificó los 46 casos de integración anteriores sin fallos y detectó un fallo en los siete nuevos: el seguimiento debía usar el permiso existente CONSULTATION_WRITE. Después de corregirlo y completar los ajustes del módulo, se repitieron los siete casos NotificationIT y todas las unitarias: BUILD SUCCESS. Los XML finales de failsafe-reports reúnen 53 casos sin fallos. No se presenta el primer comando completo como exitoso: se conservan sus resultados y la repetición focalizada.

Logs locales: backend/target/phase27-verify.log, backend/target/phase27-final-verify.log, frontend/.angular/phase27-test.log y frontend/.angular/phase27-build.log. Son artefactos de verificación, no archivos de despliegue.
 Se utilizan MySQL 8.4 aislado en Testcontainers y un adaptador de correo falso en memoria, marcado como @Primary **solo en tests**. Aunque un caso prueba autorizaciones y habilitación, ese contexto no se conecta a SMTP ni Meta.

```powershell
# Desde backend, JAVA_HOME apuntando a JDK 21:
mvn.cmd -B -ntp '-Dmaven.repo.local=target/.m2' '-Dit.test=NotificationIT' -Pmysql-it verify
mvn.cmd -B -ntp '-Dmaven.repo.local=target/.m2' '-Dvet.fiscal.worker-enabled=false' -Pmysql-it verify

# Desde frontend:
npm.cmd test
npm.cmd run build
```

TEMP/TMP se apuntaron al directorio temporal local de pruebas previamente creado, como en Fase 26. La dependencia Spring Mail se obtuvo mediante Maven; no se instalaron herramientas del sistema.

| Caso | Qué comprueba |
| --- | --- |
| Todos los orígenes | Consultas SQL de los siete tipos sobre MySQL y generación interna. |
| Doble generación | Clave de origen/canal/destinatario impide filas duplicadas. |
| Cita cambiada | Cancelación/reprogramación invalida el aviso anterior; no se manda información obsoleta. |
| Bandeja privada | Otro usuario no puede marcar una notificación ajena ni abrir historial administrativo. |
| Preferencias | Baja antes de despacho y contacto del propietario cambiado impiden el envío. |
| Autorización | Interruptor externo false, falta de autorización y frase incorrecta no llaman al transporte. |
| SMTP falso | Autorización completa produce ACCEPTED, sin afirmar entrega final ni usar red. |
| Reintentos | Fallos seguros se detienen al tercer intento; el contador no se reinicia al reanudar. |
| Incertidumbre | Timeout ambiguo y reserva externa abandonada pasan a UNKNOWN; no hay reenvío. |
| Competencia | Dos trabajadores reservan mediante SKIP LOCKED y no llaman dos veces al adaptador para un mismo trabajo. |
| Plantillas | Sin saltos de cabecera, marcadores desconocidos, evaluación recursiva o texto médico autogenerado. |
| WhatsApp | Contrato desactivado y trabajos BLOCKED; ningún ID o entrega ficticios. |
| Frontend | Permisos, bandeja real, bajas, errores y descarte de contador de sede/sesión anterior. |

Los primeros casos de integración detectaron un acceso directo a un campo de repositorio detrás de un proxy Spring; se corrigió utilizando un método del repositorio y se repitieron los casos. El primer build también detectó marcadores de plantilla que Angular interpretaba como ICU; se escaparon. No se alteraron los manejadores globales para ocultar estos errores.

## Operación y diagnóstico

- No aparecen avisos: revisar tipo/canal activo, ventana temporal, profesional responsable, permisos, sede y preferencias. Solicitar ciclo y consultar historial.
- BLOCKED: leer código, configurar/autorizar según proceda y reanudar únicamente trabajos vigentes. No interpretar como enviado.
- SKIPPED SOURCE_CHANGED: revisar en el módulo de origen; puede ser una cita reprogramada/cancelada o prevención completada.
- CONTACT_CHANGED: renovar consentimiento del propietario para su contacto actual.
- RETRY: esperar backoff; verificar conectividad. No reiniciar contadores por fuera de la aplicación.
- UNKNOWN: conciliar con proveedor/servidor SMTP antes de cualquier acción operativa posterior. La aplicación permite cancelar administrativamente, no reenviar.
- SMTP_AUTHENTICATION: revisar secretos en servidor; no copiarlos al motivo de reintento ni a capturas.
- WHATSAPP_NOT_IMPLEMENTED: comportamiento esperado de esta fase; no falta una credencial que pueda introducirse en Angular.
- Contador «—»: no hay lectura válida todavía o falló la consulta; no es un número de demostración.

No se hizo prueba visual formal en navegador, impresión o carga a volumen productivo. Antes de producción faltan aceptación visual, pruebas de un buzón autorizado, medición del volumen y procedimiento de consentimiento/baja y conciliación. No se avanzó a Fase 28.
