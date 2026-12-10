# Fase 25 · Facturación electrónica México

## Qué se entrega y qué significa “prueba”

Se implementa un módulo de Facturación con perfiles fiscales de clientes, emisor, catálogos SAT, preparación desde ventas pagadas, solicitudes persistentes, adaptador PAC, consulta, cancelación, documentos protegidos, errores y auditoría.

El proveedor inicial es **LOCAL_TEST_NO_FISCAL_VALUE**. No es un PAC autorizado ni un sandbox remoto: comprueba localmente el contrato de integración. No contacta SAT, no firma, no certifica y no genera UUID fiscal. TEST_VALIDATED significa que terminó una operación local de prueba, no que un CFDI fue timbrado ni que SAT aprobó sus datos.

El XML utiliza urn:vetmanager:fiscal:test y el PDF es un informe diagnóstico. Ambos dicen SIN VALIDEZ FISCAL. No incluyen sellos, certificados, números de certificado ni TimbreFiscalDigital. Las claves UUID internas de solicitudes son identificadores técnicos y se muestran separadas del campo UUID fiscal.

La emisión real queda bloqueada. PRODUCTION_NOT_CONFIGURED no efectúa llamadas externas; el servidor también rechaza proveedores LIVE sin homologación marcada. No se inventaron certificados ni credenciales.

Las reglas consultadas y fuentes están en [Reglas SAT 2026](../fiscal/reglas-sat-2026.md). La decisión de arquitectura y el trabajo necesario para un PAC concreto están en [ADR-025](../architecture/adr-025-pac-desacoplado.md).

## Uso en la clínica

1. Administración entra en Facturación y registra datos del emisor: RFC, nombre fiscal, código postal de expedición y régimen. No hay campos para certificados o contraseñas.
2. El operador busca al propietario y crea un perfil fiscal con RFC, nombre exacto, código postal, régimen y uso solicitado por el receptor. Correo opcional; no se pide subir constancia. Puede editar o inactivar el perfil con motivo y versión.
3. Busca una venta pagada y pulsa Preparar. Se muestran sus conceptos y total cobrado; no se altera la venta, caja ni inventario.
4. Elige el perfil receptor y forma de pago fiscal. Para ventas con propietario, el perfil debe pertenecer a ese responsable. En ventas de mostrador se elige expresamente el perfil solicitado.
5. Clasifica cada línea con clave SAT de producto/servicio, unidad, objeto de impuesto, valor unitario fiscal y descuento. Agrega traslados/retenciones cuando correspondan. Los campos de clasificación y tasa no se rellenan automáticamente.
6. Revisa datos e impuestos y guarda el borrador. El servidor valida catálogos, compatibilidad, vigencias y conciliación con cada línea cobrada y con el total de la venta.
7. Captura motivo y pulsa Enviar al proveedor de pruebas. HTTP 202 solo confirma que quedó en cola. Actualiza para ver el resultado del trabajador.
8. Descarga XML/PDF de prueba mediante endpoints autorizados. El nombre de descarga mantiene el aviso SIN VALIDEZ FISCAL.
9. Solicita consulta de estado o, con permiso, cancelación. Solicitar cancelación no equivale a que fue aceptada. En pruebas se obtiene TEST_CANCELLED, sin efecto fiscal.
10. Si hay un error definitivo de un borrador, puede archivarse localmente con motivo y prepararse otro. No se archiva localmente una emisión incierta o con UUID para volver a enviarla.

**Ejemplo aritmético ficticio:** una venta cobrada por 116.00 puede conciliar con base 100.00 y traslado 16.00 si esa es la clasificación indicada para esa operación. El sistema no determina que una consulta veterinaria tenga ese tratamiento. Una base que termine en un importe distinto al cobrado se rechaza, en vez de agregar impuestos a una venta ya cerrada.

El formato local del RFC no comprueba inscripción o coincidencia ante SAT. La validación fiscal final y las particularidades de la clínica siguen siendo responsabilidad de la configuración profesional y del PAC al habilitar emisión real.

## Catálogos y procedencia

Se verificó el enlace vigente en la página oficial del Anexo 20 el 5 de noviembre de 2026 y se descargó la edición del 29 de octubre. El recurso instalado contiene:

| Catálogo | Entradas extraídas |
|---|---:|
| Régimen fiscal | 19 |
| Uso CFDI | 24 |
| Producto/servicio | 52,513 |
| Unidad | 2,418 |
| Forma de pago | 22 |
| Objeto de impuesto | 8 |
| Código postal, ambas partes | 95,748 |
| Reglas de tasa/cuota | 19 |

La edición contiene vigencias y compatibilidad por persona/régimen. La clave histórica P01 no se acepta solo porque figure en un XSD general. Cada comprobante conserva la edición y la huella de la fuente utilizada.

Fuente: [XLS oficial SAT](http://omawww.sat.gob.mx/tramitesyservicios/Paginas/documentos/catCFDI_V_4_20261029.xls), SHA-256 ca9536cc4e4af64e2f2e0afc527f08bd0d1601e9d30a25d93dc4dcc4e256573b. El archivo se recuperó desde el enlace HTTP publicado por el SAT. La huella registra los bytes utilizados; no es un sello fiscal.

La aplicación no descarga catálogos ni ejecuta macros en tiempo de operación. Se distribuye una extracción revisada y se reinicia al actualizarla. Las fechas se verifican en la zona de agenda de la clínica. Una clave no se acepta antes de su inicio ni a partir de su fecha de fin indicada.

Los scripts auxiliares leen la estructura OLE/BIFF sin instalar Excel ni ejecutar contenido del XLS. No son un importador genérico para archivos subidos por usuarios. Cada actualización requiere revisar formatos, procedencia y resultados antes de desplegarla.

## Alcance de preparación fiscal

Alcance inicial: operación nacional nominativa, ingreso, MXN, PUE y venta pagada no reembolsada. Se admite objeto 01 sin impuestos u objeto 02 con desglose explícito, factor tasa y traslado de IVA exento. La tasa se compara con las filas vigentes del catálogo para impuesto, dirección y rango/valor fijo. Cuotas y otros objetos aparecen en el catálogo de referencia pero no se implementan en este caso de uso.

Se exige exactamente una clasificación por línea comercial. Cantidad y descripción vienen de la venta, no de texto libre del navegador. Los conceptos que requieran complementos no soportados se rechazan.

El valor unitario fiscal es explícito porque los precios comerciales de la fase 24 no distinguían bases/impuestos. No se agrega IVA automáticamente. Se calcula importe a seis decimales, descuento y bases; se agrupan impuestos por dirección, clave, factor y tasa para redondear totales MXN a dos. Deben coincidir tanto los importes finales de cada línea como el total pagado. Una diferencia se corrige en la preparación fiscal; nunca se reescribe una venta pagada.

No hay selección automática de uso, deducibilidad o régimen. La forma fiscal se revisa expresamente: “tarjeta” del punto de venta no determina crédito frente a débito. Antes de producción debe completarse la conciliación de medios de pago y todos los escenarios contratados.

El borrador conserva emisor, receptor, versión del perfil, venta, conceptos y catálogo. Cambiar un perfil después no altera esa instantánea. El emisor se configura con una guardia estable para evitar carreras incluso en su primera alta. Las modificaciones de perfiles/emisor quedan auditadas con antes/después y motivo.

## Modelo y estados

~~~mermaid
erDiagram
 PROPIETARIO ||--o{ FISCAL_CLIENTE : perfiles
 VENTA ||--o{ COMPROBANTE_FISCAL : antecedentes
 FISCAL_CLIENTE ||--o{ COMPROBANTE_FISCAL : receptor
 COMPROBANTE_FISCAL ||--|{ FISCAL_OPERACION : solicitudes
 COMPROBANTE_FISCAL ||--o{ FISCAL_DOCUMENTO : archivos
 FISCAL_OPERACION ||--o{ FISCAL_DOCUMENTO : evidencia
 COMPROBANTE_FISCAL ||--o{ FISCAL_EVENTO : auditoria
 USUARIO ||--o{ FISCAL_OPERACION : solicita
~~~

Solo puede existir un comprobante activo por venta y ambiente. Uno archivado localmente o con cancelación confirmada permite una preparación nueva, conservando todos sus antecedentes. No se implementa todavía el flujo completo de sustitución con relaciones CFDI previas.

~~~mermaid
stateDiagram-v2
 [*] --> DRAFT : Preparación inmutable
 DRAFT --> QUEUED : Solicitar
 REJECTED --> QUEUED : Reintento explícito
 QUEUED --> PROCESSING : Reclamar trabajo
 PROCESSING --> TEST_VALIDATED : Resultado local de prueba
 PROCESSING --> STAMPED : Solo adaptador real homologado
 PROCESSING --> REJECTED : Rechazo definitivo
 PROCESSING --> UNKNOWN : Respuesta incierta
 UNKNOWN --> TEST_VALIDATED : Conciliar prueba
 UNKNOWN --> STAMPED : Recuperar evidencia real
 TEST_VALIDATED --> QUEUED : Solicitar cancelación de prueba
 PROCESSING --> TEST_CANCELLED : Prueba local
 STAMPED --> QUEUED : Solicitar cancelación real
 PROCESSING --> CANCEL_PENDING : Esperando confirmación externa
 CANCEL_PENDING --> CANCELLED : Confirmación y acuse
 DRAFT --> VOID : Archivo local
 REJECTED --> VOID : Archivo local
~~~

Las consultas usan también operaciones en cola, conservando el estado conocido mientras se ejecutan. NOT_FOUND no habilita automáticamente una segunda emisión: puede existir demora de propagación y se mantiene UNKNOWN.

Una cancelación confirmada no se revierte por una consulta fallida o contradictoria. Se conserva el estado terminal y se registra la incertidumbre de esa consulta, sin reactivar el comprobante anterior ni interferir con uno nuevo. Los borradores archivados localmente no admiten consultas externas.

La base impide UUID y estados reales en TEST. El campo uuid_cfdi es único, nullable y solo lo llena el resultado de un adaptador real. No hay endpoint para que un usuario lo capture ni para convertir pruebas en producción.

## Cola, errores y reintentos

~~~mermaid
sequenceDiagram
 participant O as Operador
 participant API as Billing
 participant DB as MySQL
 participant W as Trabajador
 participant P as PacAdapter
 O->>API: Solicitud con UUID interno, versión y motivo
 API->>DB: Guardar intención y huella
 API-->>O: 202 registrada
 W->>DB: Reclamar QUEUED con SKIP LOCKED; RUNNING
 W->>P: Ejecutar fuera de transacción DB
 P-->>W: Resultado o incertidumbre
 W->>DB: Guardar estado, documentos, hashes y auditoría
 O->>API: Actualizar resultado
 API-->>O: Estado y evidencia conservados
~~~

Una operación activa por comprobante se protege con índice único, además del control de versión. La misma clave y datos devuelve el recurso previo sin repetir la solicitud. La clave reutilizada con otro actor/datos produce 409. Los reintentos conservan la clave externa del documento.

La cola no hace que dos sistemas sean una sola transacción. Si se pierde la respuesta después de aceptar, se conserva UNKNOWN y se pide STATUS por la misma referencia. No se vuelve a solicitar STAMP desde UNKNOWN. Un trabajo RUNNING abandonado más de diez minutos se marca UNCERTAIN: no se reencola a ciegas.

El proveedor local mantiene resultados en memoria para comprobar recuperación de respuesta perdida. Tras reiniciar, puede informar un resultado local ya conservado, pero no inventa el resultado de una operación desconocida. No reemplaza un servicio de reconciliación de un PAC real.

Se conservan códigos sanitizados; no cuerpos crudos de error, tokens, llaves ni contraseñas. Los errores HTTP de la aplicación usan ProblemDetail. Un error asíncrono se consulta en operaciones/eventos; un 202 no garantiza éxito.

La venta se comprueba antes de preparar/solicitar y de nuevo antes del envío. Una reversa comercial posterior no cancela documentos fiscales automáticamente. No se retienen bloqueos de caja o venta durante una llamada remota; cualquier discrepancia posterior requiere conciliación fiscal.

## XML, PDF, acuses y seguridad

Documentos inmutables en BLOB privado con SHA-256, operación de origen y fecha. Las descargas comprueban permiso y vínculo comprobante-documento, verifican el hash y usan attachment, no-store y nosniff.

PacResultVerifier rechaza mezcla de ambientes, UUID en TEST, tamaños excesivos y PDF sin cabecera. El análisis XML deshabilita DTD, entidades externas, XInclude y acceso externo. Para un resultado real exige estructura básica 4.0/TFD y correspondencia de UUID, RFC, moneda y total; una cancelación real necesita acuse.

Es una defensa de contrato, no validación criptográfica completa. Producción sigue deshabilitada hasta completar firma, XSD/matriz, cadena de confianza, semántica fiscal y homologación con el PAC seleccionado. No se implementó una llamada HTTP inventada a un proveedor aún no elegido.

No hay envío automático por correo. Se mantienen documentos originales y no se programa purga. Cifrado de respaldos, control operativo de base y política de conservación forman parte de la preparación de producción.

## Configuración y permisos

| Variable | Valor inicial | Función |
|---|---|---|
| VET_FISCAL_PROVIDER | LOCAL_TEST | Única ejecución inicial disponible. PRODUCTION_DISABLED selecciona el adaptador cerrado. Otros nombres fallan al arrancar. |
| VET_FISCAL_WORKER_ENABLED | true | Activa el trabajador de cola; false permite pruebas deterministas. |
| VET_FISCAL_POLL_MS | 3000 | Intervalo de reclamación de trabajo. No es plazo fiscal de cancelación. |

No se definieron variables con credenciales ficticias. El contrato de secretos, CSD y endpoint se establece al seleccionar PAC.

| Permiso | Acción | Roles iniciales |
|---|---|---|
| BILLING_READ | Contexto, perfiles, vistas comerciales mínimas, historial y descargas | ADMIN, CASHIER |
| BILLING_WRITE | Perfiles, preparar y archivar borradores locales | ADMIN, CASHIER |
| BILLING_STAMP | Solicitar envío y consulta | ADMIN, CASHIER |
| BILLING_CANCEL | Solicitar cancelación | ADMIN |
| BILLING_CONFIG | Emisor | ADMIN |

Spring Security valida cada endpoint. Guard y acciones ocultas son complementarios. Los tests de usuario ficticio agregan roles necesarios para preparar sus datos; no cambian permisos operativos del cajero.

## API

Base /api/v1/billing:

| Método/ruta | Uso |
|---|---|
| GET /context | Proveedor, ambiente, emisor y catálogos pequeños |
| GET /catalogs/c_ClaveProdServ?q=, /catalogs/c_ClaveUnidad?q= | Hasta 50 claves vigentes por búsqueda |
| GET /owners?q= | Identidad mínima de responsables |
| GET /clients?q=&page=0 | Perfiles, 20 por página más indicador |
| POST /clients, PUT /clients/{id} | Alta/edición/inactivación con versión y motivo |
| PUT /issuer | Configuración sin certificados |
| GET /sales?q=&page=0, GET /sales/{id} | Ventas pagadas y detalle mínimo para preparación |
| POST /invoices | Crear borrador e instantánea |
| GET /invoices?state=&page=0, GET /invoices/{id} | Historial y detalle |
| POST /invoices/{id}/stamp | Solicitud en cola |
| POST /invoices/{id}/status | Consultar/reconciliar mediante proveedor |
| POST /invoices/{id}/cancel | Motivo, sustituto cuando corresponda, razón y versión |
| POST /invoices/{id}/void | Archivo local de borrador/rechazo, sin cancelación fiscal |
| GET /invoices/{id}/documents/{document} | Documento protegido |

Comandos usan operationId, expectedVersion y reason. No son UUID fiscales. Cancelación agrega motive y replacementUuid para 01. La etapa de pruebas conserva esos datos como ejercicio del contrato, sin presentar un acuse local como respuesta SAT.

401/403: sesión/permiso; 404: recurso; 422: datos, catálogos o conciliación; 409: estado, versión, duplicidad o trabajo activo; 503: proveedor no configurado o integridad de documento. El estado desconocido del PAC no se convierte en rechazo definitivo por conveniencia.

## Archivos backend

| Archivo | Responsabilidad |
|---|---|
| backend/src/main/resources/db/migration/V17__electronic_invoicing.sql | Guardia, emisor, perfiles, comprobantes, cola idempotente, documentos, auditoría, FK, checks e índices; permisos iniciales. Evolución aditiva. |
| backend/src/main/resources/fiscal/sat-catalogs.json | Extracción fechada del XLS oficial: claves, nombres, compatibilidades, vigencias, tasas y procedencia. |
| backend/src/main/resources/application.yml | Variables del proveedor y trabajador; no secretos. |
| backend/src/main/java/com/vetmanager/billing/BillingDtos.java | Contratos de datos fiscales, conceptos, comandos, estados de respuesta y documentos. Validación de formatos y límites. |
| backend/src/main/java/com/vetmanager/billing/BillingError.java | Error de dominio con código seguro y estado HTTP. |
| backend/src/main/java/com/vetmanager/billing/SatCatalogs.java | Carga local cacheada, vigencias, persona/régimen/uso, búsquedas y tasas admitidas. |
| backend/src/main/java/com/vetmanager/billing/FiscalSnapshotBuilder.java | Datos inmutables por concepto, impuestos explícitos y conciliación sin alterar ventas. |
| backend/src/main/java/com/vetmanager/billing/BillingRepository.java | JDBC parametrizado, guardia, versiones, cola, documentos y auditoría. |
| backend/src/main/java/com/vetmanager/billing/BillingService.java | Perfiles, preparación, idempotencia, solicitudes, archivo local y descarga con integridad. |
| backend/src/main/java/com/vetmanager/billing/BillingWorker.java | Reclama tareas, libera transacción, llama al puerto y persiste resultado; recuperación de tareas abandonadas y errores sanitizados. |
| backend/src/main/java/com/vetmanager/billing/PacResultVerifier.java | Límites, ambiente, XML seguro y correspondencia básica de respuesta. |
| backend/src/main/java/com/vetmanager/billing/FiscalConfiguration.java | Selección cerrada de adaptadores y planificación del trabajador. |
| backend/src/main/java/com/vetmanager/billing/BillingController.java | REST, identidad, autorización por seguridad, validación, 202 y descargas protegidas. |
| backend/src/main/java/com/vetmanager/billing/pac/PacAdapter.java | Puerto independiente de proveedor: capacidades, request estable, resultado y acciones. |
| backend/src/main/java/com/vetmanager/billing/pac/PacFailure.java | Distingue fallo definitivo e incierto sin cargar respuestas sensibles. |
| backend/src/main/java/com/vetmanager/billing/pac/LocalTestPac.java | Ejecución local marcada, XML/PDF diagnósticos sin folio fiscal; consulta y cancelación de prueba. |
| backend/src/main/java/com/vetmanager/billing/pac/ProductionPacUnavailable.java | Cierre seguro de producción no configurada. No genera solicitudes HTTP. |
| backend/src/main/java/com/vetmanager/sales/FiscalSaleReader.java | Fachada comercial de lectura: Billing no importa repositorios internos de Ventas. |
| backend/src/main/java/com/vetmanager/security/SecurityConfig.java | Permisos por método/ruta; deniega operaciones no previstas. |
| backend/src/main/java/com/vetmanager/users/RbacService.java | Reserva los nuevos permisos del sistema. |
| backend/src/test/java/com/vetmanager/billing/FiscalRulesTest.java | Compatibilidad actual frente a claves históricas, desglose explícito y bloqueo de producción. |
| backend/src/test/java/com/vetmanager/billing/BillingIT.java | HTTP, JWT, MySQL y Flyway reales con adaptador local controlado; sin llamadas a SAT/PAC. |

Se continúa el patrón JDBC de Inventario/Compras/Ventas para bloqueos y proyecciones. Separar servicio, repositorio, puerto y trabajador evita acoplar la API comercial a un PAC; exige mantener los mapeos y probar explícitamente la consistencia eventual.

## Frontend, documentación y evidencia

| Archivo | Responsabilidad |
|---|---|
| frontend/src/app/services/billing-api.ts | Interfaces y HTTP; importes como cadenas; descarga binaria. |
| frontend/src/app/guards/billing-guard.ts | Sincroniza identidad y exige lectura fiscal. |
| frontend/src/app/features/billing/billing.ts | Perfiles, preparación explícita, catálogos, solicitudes y claves de reintento. Cambiar datos obliga a renovar la revisión. |
| frontend/src/app/features/billing/billing.html | Aviso permanente de pruebas, formularios Material, historial, documentos, operaciones y errores. Reutiliza SCSS de ventas. |
| frontend/src/app/features/billing/billing.spec.ts | Identificación de prueba, permisos, ausencia de valores fiscales supuestos y conservación de clave ante error. |
| frontend/src/app/app.routes.ts | Ruta diferida de Facturación y guard. |
| frontend/src/app/layout/navigation.ts | Nuevo destino Facturación en Operación. |
| frontend/src/app/layout/shell.ts | Visibilidad según BILLING_READ. |
| docs/fiscal/reglas-sat-2026.md | Reglas verificadas, referencias oficiales y límites de aplicación. |
| docs/architecture/adr-025-pac-desacoplado.md | Decisión, ventajas/costos y pasos de homologación. |
| docs/modules/facturacion-electronica-mexico.md | Esta guía, API, archivos y pruebas. |
| docs/modules/ventas-y-caja.md | Referencia al módulo fiscal independiente; una reversa comercial no es cancelación automática. |
| output/fiscal-sources/extract_catalogs.py | Extracción de hojas concretas OLE/BIFF, sin macros ni instalación. |
| output/fiscal-sources/normalize_catalogs.py | Normalización a recurso runtime, fechas/códigos y comprobaciones de estructura. |
| output/fiscal-sources/catalog-official.xls, catalog-source.json | Fuente pública original, URL, edición, fecha y SHA-256. No se distribuye el XLS como dependencia de ejecución. |
| output/fiscal-sources/fiscal-catalog-rows.json, extraction.log | Evidencia intermedia de lectura para revisión. |
| output/fiscal-sources/anexo20-official.html | Evidencia del enlace oficial a la edición usada. |
| output/fiscal-sources/normatividad.html, norm2026.html | Página oficial de normatividad y enlaces a modificaciones/compilaciones. |
| output/fiscal-sources/cfdv40.xsd, catCFDI.xsd | Esquemas públicos consultados; no sustituyen el XLS para vigencias. |

## Pruebas y criterio de cierre

Las pruebas cubren datos incompatibles de régimen/uso, rechazo de P01 histórico, clasificación/tasa explícita y total; snapshots conservadas al editar el cliente; documentos de prueba sin UUID/TFD/certificados; PDF con aviso; autorización de descargas; cancelación 01 sin sustituto; cancelación/consulta de prueba; reintento idempotente; timeout tras aceptar y recuperación sin segundo envío; rechazo definitivo; errores sin secretos; XML con DTD; tarea abandonada; solicitudes simultáneas; producción no configurada y LIVE no homologado.

Maven: Java 21, mvn -Pmysql-it -Dvet.fiscal.worker-enabled=false verify desde backend. Angular: npm test y npm run build desde frontend. El trabajador se invoca de forma determinista dentro de las pruebas; las bases son contenedores aislados. V17 no se aplicó a una base operativa.

Verificación del 5 de noviembre de 2026: regresión Maven completa correcta, con 21 pruebas unitarias y 42 de integración (63 en total), sin fallos ni omisiones. Tras reforzar los estados terminales y el bloqueo de LIVE no homologado, se ejecutó nuevamente verify con -Dit.test=BillingIT: las 21 unitarias y las seis de integración fiscal pasaron. Angular: 45 pruebas aprobadas y build de producción correcto. Evidencia local: backend/target/phase25-verify.log, backend/target/phase25-final-billing.log, frontend/.angular/phase25-test.log y frontend/.angular/phase25-build.log. No se afirma una revisión visual manual del navegador ni homologación con PAC remoto.

La fase termina con la infraestructura, el proveedor local, sus controles y documentación. No termina con autorización para emitir CFDI reales. Antes de ello deben seleccionarse PAC y modalidad de CSD, completar firma/validación/homologación, confirmar impuestos y plazos particulares y resolver complementos, egresos, sustitución, factura global y recuperación operacional.

No se avanza a la fase 26 sin autorización.
