# Fase 17 · Vacunación y desparasitación

## Funcionamiento

El módulo **Prevención** reúne catálogos de vacunas y antiparasitarios, aplicaciones registradas, próximas fechas, alertas y un reporte por mascota. Usa la identidad de producto, lote, consulta y aplicación existente.

Las próximas fechas son opcionales y las introduce el profesional. El sistema compara fechas para presentar alertas. La decisión sobre qué administrar, la dosis, la vía y el intervalo corresponde al veterinario. Los campos permanecen vacíos hasta la captura o selección del usuario. La unidad del catálogo se propone al seleccionar el producto y puede ajustarse en el registro.

## Flujo de una clínica

1. Administración entra en **Prevención**, registra un producto con SKU, tipo, fabricante, unidad y control de lote. Para vacunas, se exige lote en la aplicación, de acuerdo con la restricción del modelo aprobado.
2. Administración registra los lotes externos del producto con código y caducidad. El registro puede conservar lotes antiguos para documentar aplicaciones históricas. Un lote que estaba caducado en el momento de aplicación se rechaza.
3. El veterinario abre una consulta desde **Consultas** y pulsa **Vacunas y desparasitación**. Selecciona la consulta, el producto y el lote cuando corresponda, y captura fecha, dosis, unidad, vía, observaciones y próxima fecha indicada.
4. La aplicación identifica al paciente mediante la consulta y obtiene al profesional y al usuario desde la sesión. Solo el responsable activo puede registrar aplicaciones en una consulta abierta de un paciente activo.
5. En **Recordatorios y alertas**, el profesional consulta fechas vencidas, de hoy y próximas dentro de una anticipación de 0 a 365 días. El calendario mensual muestra las fechas pendientes. Estos avisos funcionan dentro de la aplicación.
6. Para la próxima dosis, abre una nueva consulta si la anterior ya finalizó, pulsa **Registrar seguimiento** en el recordatorio y selecciona la consulta actual. Se conserva el enlace con la dosis anterior. Ambas aplicaciones permanecen en el historial y el pendiente anterior deja de aparecer.
7. Busca una mascota para consultar o imprimir su reporte preventivo. El expediente también incorpora eventos de desparasitación en su línea de tiempo.

Por ejemplo, si el profesional registra una aplicación para Luna e indica revisión preventiva el 12 de diciembre, esa fecha aparece como próxima. Si transcurre sin un seguimiento registrado, aparece como vencida. El sistema conserva esa indicación y su historial.

## Datos y relaciones

~~~mermaid
erDiagram
    PRODUCTO ||--o| PRODUCTO_PREVENTIVO : clasifica
    PRODUCTO ||--o{ LOTE : identifica
    MASCOTA ||--o{ CONSULTA : recibe
    CONSULTA ||--o{ APLICACION : documenta
    PRODUCTO ||--o{ APLICACION : administra
    LOTE o|--o{ APLICACION : traza
    VETERINARIO ||--o{ APLICACION : aplica
    APLICACION o|--o| APLICACION : seguimiento
~~~

- `producto_preventivo` añade tipo y fabricante al producto compartido con inventario. El SKU sigue siendo único en la tabla de productos.
- Las clases `Vaccine` y `DewormingProduct` representan las vistas del catálogo por categoría. `VaccineApplication` y `DewormingApplication` representan sus registros históricos. Comparten el almacenamiento y los contratos comunes para mantener las relaciones existentes.
- Una aplicación referencia una consulta, un producto, un profesional y opcionalmente un lote. La mascota se deriva de la consulta. La clave foránea compuesta comprueba que el lote pertenezca al producto.
- El fabricante se copia al registrar cada aplicación, conservando el dato conocido en ese momento. Las aplicaciones anteriores a esta fase conservan el fabricante desconocido y se muestran como dato histórico sin informar.
- El campo `seguimiento_de_id` enlaza una aplicación con su antecedente del mismo producto y paciente. El índice único permite un solo seguimiento directo. Una cadena puede continuar con el seguimiento de la aplicación más reciente.
- La API ofrece inserción y lectura de aplicaciones. El sello de registro y el usuario se conservan en `creado_en` y `creado_por`.
- Las nuevas altas de lotes en esta pantalla se identifican como externas. La selección también reconoce lotes propios ya existentes. El módulo documenta las aplicaciones clínicas; los movimientos de existencias pertenecen al flujo de inventario.

## Reglas implementadas

| Regla | Validación |
| --- | --- |
| Responsable | La sesión debe pertenecer al veterinario responsable activo, con rol y permiso de escritura. |
| Contexto | Se requiere consulta abierta y paciente activo. Las aplicaciones permanecen legibles después del cierre según el alcance de lectura. |
| Fecha | La aplicación debe estar en el pasado o presente. La próxima fecha, si se indica, debe ser posterior a la fecha clínica de aplicación. |
| Lote | Se exige para vacunas y productos marcados con control de lote. Se valida producto, código, caducidad y fecha de aplicación. |
| Dosis | Valor positivo con hasta seis decimales, unidad y vía obligatorias. |
| Seguimiento | Mismo paciente, producto y tipo, con fecha posterior y sin seguimiento ya existente. |
| Privacidad | El servidor filtra por consultas propias o autorizadas en `consulta_acceso`. Los endpoints clínicos requieren permiso de lectura. |
| Recordatorios | Solo fechas con indicación explícita, aplicaciones sin sucesor y pacientes activos. |
| Concurrencia | La escritura usa transacción y bloqueos. La restricción única impide dos sucesores del mismo antecedente. |

El calendario y la comparación de fechas usan `VET_CLINIC_ZONE`, compartida con Agenda. El formulario de aplicación recibe hora local del navegador y la convierte a UTC. El reporte etiqueta las horas históricas en UTC.

## Permisos

| Permiso | Rol inicial | Uso |
| --- | --- | --- |
| `PREVENTIVE_READ` | Veterinario | Historial autorizado, calendario y recordatorios. |
| `PREVENTIVE_WRITE` | Veterinario | Registro de aplicaciones en consultas propias abiertas. |
| `PREVENTIVE_CONFIG` | Administración | Alta de productos y lotes. |

El permiso de configuración da acceso al catálogo. Los reportes clínicos exigen lectura y un vínculo con las consultas del paciente. El guard de Angular facilita la navegación y el servidor verifica cada solicitud.

## API

Base `/api/v1/preventive`.

| Endpoint | Resultado |
| --- | --- |
| `GET /catalog` | Vacunas, antiparasitarios, lotes y consultas abiertas propias. |
| `POST /catalog/products` | Crea producto compartido y clasificación preventiva en una transacción. |
| `POST /catalog/lots` | Registra un lote externo con fecha de caducidad. |
| `POST /applications` | Registra una aplicación con seguimiento opcional. |
| `GET /pets/{pet}` | Historial de vacunas y desparasitación visible para la sesión. |
| `GET /calendar?from=AAAA-MM-DD&until=AAAA-MM-DD` | Pendientes en un rango de hasta 366 días. El límite final es exclusivo. |
| `GET /reminders?days=7` | Vencidas, de hoy y próximas dentro del plazo indicado. |

Las respuestas clínicas usan `Cache-Control: no-store`. Los errores incluyen 401 sin sesión, 403 sin permiso o contexto de escritura, 404 para historial fuera de alcance, 422 para datos incompatibles y 409 para códigos o seguimientos duplicados.

## Archivos creados o modificados

| Archivo | Responsabilidad |
| --- | --- |
| `backend/src/main/resources/db/migration/V9__preventive_care.sql` | Clasificación de productos, fabricante y observaciones históricas, y permisos iniciales. |
| `Vaccine.java`, `DewormingProduct.java` | Vistas de catálogo y comprobación de categoría. |
| `VaccineApplication.java`, `DewormingApplication.java` | Vistas históricas de aplicaciones por categoría. |
| `PreventiveDtos.java` | Contratos de productos, lotes, aplicaciones, calendarios y validaciones. |
| `PreventiveRepository.java` | Persistencia JDBC y filtros de alcance, lotes, antecedentes y pendientes. |
| `PreventiveService.java` | Reglas de aplicación, seguimiento, caducidad y fechas. |
| `PreventiveController.java` | API REST, validación, permisos a través de Spring Security y respuestas privadas. |
| `MedicalRepository.java` | Añade desparasitación a la línea de tiempo del expediente. |
| `SecurityConfig.java`, `RbacService.java` | Autorización de rutas y reserva de permisos del módulo. |
| `AuthenticationIT.java` | Integración MySQL para catálogos, lotes, seguimiento, recordatorios e historial. |
| `frontend/src/app/services/preventive-api.ts` | Tipos y cliente HTTP. |
| `frontend/src/app/guards/preventive-guard.ts` | Acceso a la ruta por permisos. |
| `features/preventive/preventive.ts` | Coordinación de formularios, catálogo, reportes y fechas. |
| `features/preventive/preventive.html` | Formularios Angular Material, alertas, calendario y reporte. |
| `features/preventive/preventive.scss` | Distribución adaptable y presentación de impresión. |
| `app.routes.ts`, `layout/navigation.ts`, `layout/shell.ts` | Ruta y menú con permisos. |
| `features/consultations/consultations.ts`, `consultations.html` | Enlace desde una consulta. |
| `features/medical/medical-record.ts`, `medical-record.html` | Etiqueta de desparasitación y acceso al reporte desde el expediente. |
| `frontend/src/styles.scss` | Ajustes de impresión del reporte. |
| `app.routes.spec.ts` | Verifica configuración por permisos, calendario y obligatoriedad de lote. |

## Verificación realizada

Pasaron 15 pruebas unitarias y 15 de integración del backend sobre MySQL, además de 24 pruebas del frontend y la compilación de producción. La integración comprobó lotes caducados, obligatoriedad de lote, aplicación de vacuna y antiparasitario, fabricante histórico, seguimiento incompatible y duplicado, resolución de recordatorios, rechazo de escritura tras cierre y restricción de lectura.

En backend ejecuta `mvn.cmd -Pmysql-it verify` con Java 21 y Docker. En frontend ejecuta `npm.cmd test` y `npm.cmd run build`.
