# Fase 26 · Reportes y estadísticas

## Qué contiene y por qué

Este módulo convierte las operaciones registradas en información administrativa. Incluye once reportes, filtros por periodo y sucursal autorizada, tablas paginadas, gráficas con valores textuales, Excel, PDF e impresión. No contiene datos ficticios ni interpreta resultados clínicos. Los valores vacíos significan que no existen operaciones coincidentes; no representan una estimación.

Se revisaron los requerimientos RF-20/RF-22, la arquitectura del monolito modular y el sistema de diseño. La ampliación a varias sucursales fue elegida expresamente por el usuario durante esta fase. El piloto anterior de una sede permanece documentado como antecedente; véase el [complemento de sucursales](../architecture/sucursales-y-reportes.md).

## Cómo usarlo

1. Iniciar sesión nuevamente para obtener los permisos nuevos del rol.
2. Elegir la **sucursal de operación** en el encabezado. Cambiarla lleva al inicio para evitar continuar un formulario con datos de otra sede.
3. Abrir **Reportes**, elegir tipo, desde/hasta y una sucursal o todas las autorizadas. Consultar.
4. Leer la definición del indicador, sus unidades y periodo. Las gráficas agregan todo el resultado, aunque la tabla esté paginada.
5. Exportar Excel/PDF o imprimir el PDF completo si se tiene REPORT_EXPORT. La exportación utiliza los filtros de la consulta mostrada, aunque después se editen los controles.

Ejemplo: una venta de $1,000 pagada con $600 en efectivo y $400 por tarjeta es **una venta de $1,000**, y **dos cobros que suman $1,000**. El fondo inicial de caja de $500 no aumenta los ingresos reportados.

## Definiciones y consultas

Todas las consultas usan parámetros enlazados; el tipo de reporte es un enum, nunca un nombre de tabla proporcionado por el cliente. El rango temporal es `[inicio local, inicio del día siguiente al hasta)`, convertido a UTC por Java. Así se incluye un evento de las 23:59 locales sin exigir tablas de zonas horarias de MySQL.

| Reporte | Fuente y fecha | Agrupación e interpretación |
| --- | --- | --- |
| Pacientes registrados | mascota.creado_en | Día, sucursal de alta, especie y estado actual. No muestra nombres, contactos ni antecedentes. |
| Consultas | consulta.creado_en | Día y sucursal de atención; borrador/finalizada según cerrado_en actual. No equivale a consultas cerradas en ese periodo. |
| Citas | cita.inicio | Fecha programada y estado actual. Incluye COMPLETED/CANCELLED y los otros estados. Una cancelación de hoy para una cita de la semana próxima pertenece a la semana próxima. |
| Vacunas | aplicacion.aplicado_en, tipo VACUNA | Número de aplicaciones por producto, no suma dosis de unidades diferentes. |
| Medicamentos vendidos | venta_linea + venta + producto | Productos explícitamente clasificados actualmente como medicamentos; cantidades e importes netos de devoluciones. Los productos sin clasificar quedan excluidos y la definición advierte esta limitación. No inferir medicamentos por nombre. |
| Inventario | movimiento_stock.delta, creado_en anterior al corte | Suma histórica por lote y sucursal. Desde no cambia este saldo; hasta determina el corte. Conserva unidades separadas y no calcula valoración sin costos completos. |
| Próximos a caducar | Saldo al corte + lote.caduca_en | Lotes con saldo y caducidad entre hasta y hasta + horizonte configurable (0–365 días). Los ya vencidos se consultan en inventario. |
| Ventas | venta.confirmado_en y reembolso.creado_en | Confirmadas menos devoluciones, cada evento en su fecha. Las ventas pendientes/canceladas no cuentan. |
| Ingresos | pago.creado_en y reembolso.creado_en | Cobros menos reembolsos por método, en la sucursal del turno. Excluye apertura, depósitos y retiros manuales. No es ingreso fiscal devengado. |
| Gastos | gasto_administrativo.fecha | Gastos registrados como pagados y reversión compensatoria. No transforma una orden de compra en gasto ni resta caja automáticamente. MXN explícito. |
| Rendimiento por veterinario | consulta.creado_en y cita.inicio | Volúmenes por profesional, estado, día y sucursal; citas y consultas son unidades distintas. No es una calificación clínica. |

Los estados y las etiquetas de catálogo son los actuales; los movimientos económicos conservan fechas e importes registrados. Un reporte de citas antiguo puede cambiar si hoy se cancela una cita de ese periodo. No es una fotografía histórica de estados. Los reportes financieros conservan los eventos de devolución en su fecha y no reescriben una venta de otro mes.

### SQL y optimización

ReportService construye una CTE `dias` con los inicios/finales UTC de cada día (máximo 366). Las subconsultas seleccionan eventos con `sucursal_id IN (:branches) AND fecha >= :start AND fecha < :end`. Después se unen a dias, agrupan en MySQL y limitan el resultado a 5001 grupos. No se descargan expedientes, entidades JPA completas ni todos los movimientos a Angular.

Ejemplo conceptual de consultas:

```sql
SELECT d.fecha, c.sucursal_id, COUNT(*)
FROM consulta c JOIN dias d ON c.creado_en >= d.inicio AND c.creado_en < d.fin
WHERE c.sucursal_id IN (:branches)
  AND c.creado_en >= :start AND c.creado_en < :end
GROUP BY d.fecha,c.sucursal_id;
```

Ejemplo de inventario:

```sql
SELECT sucursal_id,lote_id,SUM(delta)
FROM movimiento_stock
WHERE sucursal_id IN (:branches) AND creado_en < :end
GROUP BY sucursal_id,lote_id;
```

V18 incorpora índices por sucursal/fecha para pacientes, consultas, citas, aplicaciones, ventas y stock; también por fecha de pagos/reembolsos y por venta/tipo/producto para líneas. Las consultas no aplican DATE() a la columna de búsqueda temporal. Las uniones utilizan PK/FK.

Los agregados se leen dentro de una transacción de solo lectura REPEATABLE_READ: totales, gráfica y página proceden del mismo conjunto. La suma monetaria usa BigDecimal y JSON decimal en texto para evitar redondeos de JavaScript. Las escalas visuales usan Number; los números mostrados son los del servidor. Cada unidad y moneda tiene su propio total; no se suman tabletas, mililitros y servicios.

El límite es 5000 **grupos**, no 5000 operaciones. Si se excede, se devuelve 422 y se pide reducir filtros; nunca se exporta silenciosamente una parte. La página admite 1–100 filas. Con mucho historial, el inventario debe sumar sus movimientos previos al corte; antes de millones de movimientos se debe medir con EXPLAIN ANALYZE y valorar saldos de apertura por periodo o una réplica de lectura. No se afirma haber realizado una prueba de carga productiva.

## Seguridad

| Permiso | Alcance |
| --- | --- |
| REPORT_PATIENTS | Altas de pacientes |
| REPORT_CLINICAL | Consultas y vacunas agregadas |
| REPORT_APPOINTMENTS | Citas |
| REPORT_MEDICINES | Cantidades de medicamentos; importes solo con REPORT_FINANCE |
| REPORT_INVENTORY | Inventario y caducidades |
| REPORT_FINANCE | Ventas, ingresos, gastos y valores monetarios |
| REPORT_STAFF | Nombres y actividad de profesionales |
| REPORT_EXPORT | Exportar/imprimir, además del permiso del reporte |
| EXPENSE_WRITE | Registrar y revertir gastos |
| BRANCH_MANAGE | Administrar sedes y asignaciones |
| BRANCH_ALL | Acceder a todas las sucursales; solo activas para operar, también inactivas para reportes |

ADMIN recibe todos. VETERINARIAN: pacientes, consultas y citas; RECEPTIONIST: pacientes y citas; ASSISTANT: citas; PHARMACIST: inventario y medicamentos. Exportar y finanzas no se conceden a estos roles por defecto. CASHIER conserva sus permisos operativos; el administrador debe concederle explícitamente reportes financieros si corresponde.

Las sedes inactivas conservan sus reportes históricos para usuarios autorizados y no admiten operaciones nuevas. El backend verifica tipo, exportación y sucursales incluso si se llama directamente a la API. `branchId=0` significa todas **las autorizadas**, no todas las existentes. Las respuestas y archivos llevan Cache-Control: no-store. Las exportaciones registran actor, filtros, formato, cantidad de grupos y hora; no guardan tokens ni datos clínicos en logs. Los reportes no exponen teléfonos, correos, direcciones, notas clínicas ni datos fiscales.

## Archivos nuevos

### Backend

| Archivo en backend/src/main/java/com/vetmanager | Funcionamiento |
| --- | --- |
| reports/ReportType.java | Lista cerrada de reportes, etiquetas y permiso requerido. |
| reports/ReportService.java | Valida alcance/fechas, construye SQL agregado, aplica sucursales autorizadas, calcula totales y series y pagina el resultado. Define las reglas de cada indicador. |
| reports/ReportController.java | API REST de contexto, consulta y archivos; registra exportaciones y operaciones de gastos; convierte errores de dominio a ProblemDetail. |
| reports/ReportExport.java | Crea XLSX OOXML mediante ZIP/XML y PDF con PDFBox existente; incluye periodo, sedes, fecha de generación, definición y totales. No añade dependencias. |
| reports/ExpenseService.java | Gastos append-only (solo se agregan registros), idempotencia con UUID/huella, responsable, comprobante y reversiones vinculadas. Bloquea gasto original al revertir. |
| branches/BranchScope.java | Contexto de sucursal por petición mediante ThreadLocal, con limpieza final. El valor 1 conserva compatibilidad de llamadas internas existentes. |
| branches/BranchError.java | Error de dominio con estado HTTP. |
| branches/BranchService.java | Administración con versión, auditoría y asignación de sucursales; resuelve accesos vigentes. Impide desactivar sedes con cajas abiertas. |
| branches/BranchFilter.java | Valida X-Branch-Id después de autenticar el JWT, establece contexto y lo limpia aun si hay errores. No confía en el selector Angular. |
| branches/BranchController.java | Contexto permitido, alta/edición lógica y administración de accesos; deshabilita el registro servlet duplicado del filtro. |

`backend/src/main/resources/db/migration/V18__branches_and_reports.sql` crea sucursales/accesos/auditoría, atribuye datos anteriores a Clínica original, separa existencia por lote/sucursal, añade clasificación nullable de medicamentos, gastos inmutables y auditoría de exportación; crea índices y permisos.

### Frontend

| Archivo en frontend/src/app | Funcionamiento |
| --- | --- |
| core/branch-selection.ts | Señal de selección en memoria; no contiene secretos ni añade persistencia de tokens. |
| services/branch-api.ts | Contratos TypeScript y llamadas HTTP de sucursales y asignaciones. |
| guards/report-guard.ts | Protege navegación y actualiza identidad; el servidor sigue siendo autoridad. |
| features/reports/reports.ts | Filtros, consulta, gráficas por unidad, paginación, archivos, gastos y administración de sucursales según permisos. Conserva filtros aplicados para exportar. |
| features/reports/reports.html | Formularios, tarjetas Material, tabla semántica con caption, controles con etiquetas y errores accesibles. Muestra definiciones y periodo. |
| features/reports/reports.scss | Distribución adaptable, desbordamiento local de tablas y contraste acorde al diseño. |
| features/reports/reports.spec.ts | Verifica consulta por sede, periodo visible, ausencia de acciones no autorizadas y estado de error. |

### Archivos modificados

| Archivo | Motivo |
| --- | --- |
| backend/.../security/SecurityConfig.java | Reglas REST de reportes/sucursales y filtro posterior al JWT; CORS acepta X-Branch-Id. |
| backend/.../users/RbacService.java | Reconoce nuevos permisos como capacidades protegidas del sistema. |
| backend/.../pets/Pet.java | Persiste sucursal de alta sin cambiar identidad ni propietario responsable. |
| backend/.../appointments/Appointment.java | Conserva sucursal de la cita. |
| backend/.../appointments/AppointmentQueries.java | Agenda y acceso a cita se filtran por sucursal; se mantienen conflictos del veterinario entre sedes. |
| backend/.../medical/Consultation.java | Persiste sucursal donde se abrió la consulta. |
| backend/.../medical/PreventiveRepository.java | Aplicaciones atribuidas a la sede; exige consulta correspondiente al contexto. |
| backend/.../inventory/InventoryDtos.java | Campo nullable medication: verdadero, falso o desconocido. |
| backend/.../inventory/InventoryRepository.java | Saldos, bloqueos, ajustes y movimientos por sucursal; catálogos y lotes compartidos. |
| backend/.../inventory/InventoryStock.java | Huella de idempotencia distingue sucursales nuevas y conserva el formato previo en Clínica original para mantener reintentos existentes. |
| backend/.../purchases/PurchaseRepository.java | Orden, lectura y bloqueo por sede; recepciones derivan de la orden. |
| backend/.../sales/SaleRepository.java | Venta, listado y bloqueo por sede; detalles/pagos dependen de la venta validada. |
| backend/.../cash/CashRepository.java | Cajas y turnos pertenecen a una sede; conserva una sesión abierta global por cajero. |
| backend/.../billing/BillingRepository.java | Comprobantes filtrados mediante la sucursal de su venta. Emisor fiscal compartido. |
| backend/.../billing/BillingWorker.java | Obtiene sucursal de la venta al procesar trabajos globales y restaura contexto; conserva proveedor fiscal de prueba existente. |
| backend/src/test/.../billing/BillingIT.java | Verifica que el trabajador fiscal resuelva/restaure la sucursal y mantenga el resultado claramente de prueba. |
| backend/src/test/.../reports/ReportExportTest.java | Comprueba XLSX válido sin fórmulas y PDF paginado sin pérdida del último registro. |
| backend/src/test/.../sales/SalesIT.java | Casos de SQL de los once reportes, archivos, acceso entre sedes, existencias, reversiones y cobros divididos con límites de día local. |
| frontend/.../app.routes.spec.ts | Provee contexto de sucursales explícito en las pruebas de navegación. |
| frontend/.../core/api-interceptors.spec.ts | Verifica que X-Branch-Id no se envíe a autenticación ni a sitios externos. |
| frontend/.../app.routes.ts | Ruta diferida de reportes con guard; elimina placeholder anterior. |
| frontend/.../core/api-interceptors.ts | Añade X-Branch-Id a peticiones de negocio de la API propia; no lo envía a servicios externos ni autenticación. |
| frontend/.../services/auth-service.ts | Limpia la selección al terminar sesión. |
| frontend/.../layout/shell.ts, shell.html y shell.scss | Selector global de sede y menú Reportes según permisos. |
| frontend/.../services/inventory-api.ts | Contrato medication compatible con registros existentes. |
| frontend/.../features/inventory/inventory.ts e inventory.html | Selector de clasificación explícita; conserva el valor al editar productos. |

## Exportaciones

Excel es un archivo .xlsx real con cadenas inlineStr, sin fórmulas, macros ni enlaces externos. Las cadenas evitan pérdida de precisión decimal e inyección de fórmulas; para análisis numérico adicional Excel puede requerir convertir las columnas de valores a número. El PDF conserva todos los grupos, ajusta líneas al ancho, pagina y repite contexto y encabezado. Los caracteres que Helvetica no admite se sustituyen por `?`; queda pendiente incorporar una fuente Unicode embebida si la clínica usa alfabetos fuera de ese repertorio. Impresión utiliza el mismo PDF completo, no la página visible de la tabla.

Cada descarga recalcula el reporte con sus filtros y registra la hora del nuevo corte; si hubo operaciones entre la consulta y la descarga puede haber diferencias legítimas. No es un sistema de archivos congelados ni firma de reportes.

## Pruebas y decisiones a revisar

Las verificaciones se documentan en [validación de la fase](../setup/verificacion-fase-26.md). No se prueba con credenciales ni datos reales. Antes de uso operativo, revisar atribución de datos antiguos, asignaciones, clasificación farmacéutica, categorías y procedimiento de gastos, moneda única MXN, política de reportes agregados por rol y volumen esperado. No se ha iniciado la Fase 27.
