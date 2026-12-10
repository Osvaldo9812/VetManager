# Fase 22 · Farmacia e inventario

## Uso y alcance

La fase 24 conecta [Ventas y caja](ventas-y-caja.md): el cobro usa salidas FEFO en la misma transacción que pagos y caja. Una reversa solo reintegra la cantidad física apta capturada, al lote original y con nueva validación de caducidad.

La fase 23 incorpora [Compras y proveedores](compras-y-proveedores.md): las recepciones generan entradas con costo y lote, y las devoluciones generan bajas del lote de origen. Se reutilizan proveedores y movimientos de esta fase; crear una orden no aumenta el stock.

La sección **Inventario** permite buscar productos por nombre/SKU y estado, editar su catálogo, registrar proveedores, categorías y presentaciones, abrir lotes propios, registrar entradas, salidas y ajustes, consultar caducidades, alertas e historial y descargar existencias en CSV. Usa Angular Material y los patrones de formularios y paneles de las fases anteriores.

1. El farmacéutico registra un producto indicando SKU único, unidad de almacén, mínimo, control de lote y marca de receta. Puede asociar categoría y presentación.
2. Crea un lote propio con código y caducidad; este comienza con saldo cero. Registra la entrada con cantidad, proveedor opcional y motivo.
3. Consulta FEFO antes de una salida o selecciona expresamente un lote. Confirma la cantidad y el motivo. El servidor vuelve a validar el saldo y la caducidad.
4. Para corregir un conteo físico, selecciona el lote, revisa el saldo observado y captura la cantidad contada y el motivo. Un cambio concurrente obliga a recargar y revisar el conteo.
5. Revisa las alertas de mínimo, próxima caducidad y caducidad vencida. Retira físicamente los productos vencidos mediante una baja; no desaparecen automáticamente del almacén.

Ejemplo ficticio: hay dos lotes utilizables de un producto, con 2 y 3 unidades, que caducan en fechas sucesivas. Para una salida de 3, FEFO propone 2 del primero y 1 del segundo. Un lote vencido con saldo conserva su existencia contable, aparece en alertas y queda excluido de la venta y del consumo.

La salida `SALE` representa el movimiento de almacén asociado a una venta. No crea venta comercial, cobro, compra ni factura. La integración comercial utilizará `issueForSale` dentro de su transacción en la fase correspondiente. La marca de receta es información del catálogo; esta fase no implementa un flujo de dispensación con validación de recetas.

## Cantidades, lotes y seguridad transaccional

**FEFO** significa *First Expired, First Out*: se prioriza el lote cuya caducidad llega antes. Se ordena por caducidad ascendente e ID para desempatar; los lotes sin caducidad quedan al final. Una sugerencia no reserva stock. La salida real se calcula y valida otra vez dentro de la transacción.

Todas las cantidades se guardan en `DECIMAL(18,6)` y se calculan con `BigDecimal`; viajan como cadenas a Angular para conservar precisión. La unidad es la unidad base del producto. Una presentación de caja con 10 unidades describe su envase; no multiplica automáticamente entradas ni convierte dosis. Tras movimientos o aplicaciones clínicas se conservan la unidad y el control de lote para no reinterpretar el historial.

Una **transacción** confirma todos sus cambios o los revierte. Las operaciones bloquean primero el usuario activo y después el producto mediante `SELECT ... FOR UPDATE`; las modificaciones del mismo producto se serializan incluso si usan diferentes lotes. Después se bloquea el saldo y se guarda el movimiento con saldo anterior y posterior. Se usa aislamiento `READ_COMMITTED`. Esto evita vender dos veces la última unidad. La restricción `CHECK(cantidad>=0)` añade protección en MySQL. El bloqueo por producto es sencillo y seguro, aunque limita el paralelismo de productos muy demandados.

Un **ajuste** no modifica movimientos anteriores: genera un delta que lleva el saldo a la cantidad contada. Incluye la versión de saldo observada; si cambió, responde 409. El frontend conserva esa versión aunque otras consultas actualicen el saldo mostrado. Una baja `DISPOSAL` exige lote explícito, puede retirar productos vencidos o inactivos y nunca permite saldo negativo.

Entradas, salidas y ajustes requieren `operationId` UUID. El servidor conserva usuario y huella SHA-256 de los datos. Reintentar el mismo UUID con los mismos datos devuelve los movimientos originales; cambiar los datos con ese UUID responde 409. Angular conserva la clave tras un error y la renueva al editar o confirmar. La idempotencia evita duplicar movimientos por reintentos de red. No sustituye la revisión humana de operaciones capturadas dos veces con identificadores nuevos.

Los lotes `EXTERNO` del historial preventivo no son existencias propias. No aceptan movimientos de almacén. Los productos sin control de lote usan un lote interno `SIN_LOTE`; los demás requieren lote propio con caducidad. La migración inicializa los lotes propios existentes a cero: no inventa saldos a partir de aplicaciones históricas. Las existencias iniciales deben registrarse mediante entradas documentadas.

Se permite contabilizar una recepción vencida para reflejar lo que existe físicamente; genera alerta y solo puede retirarse por baja o corregirse mediante conteo. La caducidad se compara con la fecha de la zona de agenda configurada. El día de caducidad se considera utilizable, y el siguiente ya vencido; revisar esta decisión con la clínica.

## Integración clínica

Prevención conserva sus identidades de producto, lote y aplicación. Con lote propio exige `stockQuantity`, cantidad explícita en la unidad de almacén; se registra por separado de dosis y unidad clínica. La aplicación y el movimiento `CLINICAL` comparten transacción. Si falta stock, ambos se revierten. Cada movimiento clínico enlaza una aplicación única. El profesional no necesita permiso de movimientos manuales para registrar su aplicación autorizada.

Los lotes externos siguen documentando administraciones históricas sin descontar almacén y rechazan `stockQuantity`. No se convierten dosis ni se recomiendan tratamientos. La administración de medicamentos de hospitalización conserva su comportamiento previo; no se deduce un consumo de almacén sin producto, lote y cantidad expresos. Su integración adicional queda pendiente de definición.

## Modelo de datos

```mermaid
erDiagram
  PRODUCTO_CATEGORIA o|--o{ PRODUCTO : clasifica
  PRODUCTO_PRESENTACION o|--o{ PRODUCTO : presenta
  PRODUCTO ||--o{ LOTE : identifica
  LOTE ||--o| EXISTENCIA : saldo_propio
  PRODUCTO ||--o{ MOVIMIENTO_STOCK : conserva_snapshot
  LOTE ||--o{ MOVIMIENTO_STOCK : traza
  INVENTARIO_OPERACION ||--|{ MOVIMIENTO_STOCK : agrupa
  PROVEEDOR o|--o{ MOVIMIENTO_STOCK : origen_entrada
  USUARIO ||--o{ INVENTARIO_OPERACION : responsable
  APLICACION o|--o| MOVIMIENTO_STOCK : consumo_clinico
```

`Product` reutiliza `producto` en lugar de duplicar el catálogo preventivo. `ProductCategory` y `ProductPresentation` son referencias opcionales. `ProductBatch` reutiliza `lote`; un lote agrupa varias recepciones del mismo producto. El proveedor pertenece a la entrada, pues distintos proveedores pueden entregar el mismo lote de fabricación. `InventoryMovement` guarda producto, SKU, unidad y proveedor de ese momento. `StockAdjustment` es un comando que genera movimiento; `StockAlert` es una proyección calculada, no una tabla redundante.

El historial no tiene endpoints de borrado ni edición de movimientos. La inactivación del producto es lógica y bloquea nuevas entradas/ventas/consumos; permite baja y conteo. Código y caducidad de lote se conservan. Proveedores pueden inactivarse sin romper movimientos anteriores. Catálogos y proveedores registran actor; productos/proveedores y lotes generan eventos con datos y motivo. Los eventos de producto y sus últimos 50 movimientos aparecen en el detalle; el historial paginado permite consultar movimientos anteriores.

## Permisos y API

| Permiso | Uso | Roles iniciales |
|---|---|---|
| `INVENTORY_READ` | Catálogo, saldos, FEFO, alertas, historial | ADMIN, PHARMACIST, VETERINARIAN |
| `INVENTORY_CATALOG` | Productos, categorías, presentaciones, proveedores, lotes | ADMIN, PHARMACIST |
| `INVENTORY_MOVE` | Entradas, ventas de almacén, consumos, bajas | ADMIN, PHARMACIST |
| `INVENTORY_ADJUST` | Conteos físicos | ADMIN, PHARMACIST |
| `INVENTORY_EXPORT` | Descargar CSV | ADMIN, PHARMACIST |

Las reglas se comprueban en Spring Security además de guard y botones Angular. Un GET sin sesión devuelve 401; una cuenta sin permiso recibe 403. Los errores de datos usan 422, los conflictos de saldo/versión/operación usan 409. Las respuestas no deben cachearse. No se registran tokens ni credenciales.

Base `/api/v1/inventory`:

| Método y ruta | Función |
|---|---|
| GET `/context` | Categorías, presentaciones, proveedores y fecha local |
| GET `/products?q=&state=ACTIVE&page=0` | Búsqueda paginada de 20 productos y fila adicional para siguiente página |
| GET `/products/{id}` | Producto, lotes propios, movimientos y cambios de catálogo recientes |
| POST `/products`, PUT `/products/{id}` | Alta/edición con motivo y control de versión |
| POST `/categories`, `/presentations` | Alta de catálogos |
| POST `/suppliers`, PUT `/suppliers/{id}` | Alta/edición de proveedor |
| POST `/batches` | Lote propio con saldo inicial cero |
| POST `/entries`, `/out`, `/adjustments` | Comandos transaccionales de stock |
| GET `/products/{id}/fefo?quantity=3` | Distribución sugerida por lote |
| GET `/movements?productId=1&batchId=2&page=0` | Historial paginado, filtros opcionales |
| GET `/alerts?days=30` | Bajo mínimo, vencidos y próximos a vencer, intervalo 0–365 días |
| GET `/reports/stock.csv?q=&state=ALL` | Reporte completo del filtro, independiente de la página |

Ejemplo de salida (IDs ficticios):

```json
{"operationId":"88f579dd-c8b8-4274-a087-3675b14f835c","productId":1,"purpose":"SALE","quantity":"3","reason":"Salida documentada"}
```

Omitir `batchId` solicita distribución FEFO. Incluirlo fuerza ese lote y sus validaciones. `supplierId` es opcional en entradas. El CSV incluye totales, disponibles y mínimos por producto; usa UTF-8, escapado de comillas y protección contra fórmulas de hoja de cálculo. Los avisos se calculan al consultar; no envían correos ni notificaciones externas.

## Archivos creados y modificados

Rutas relativas a la raíz del proyecto; cada archivo cumple una responsabilidad:

| Archivo backend | Responsabilidad y decisión |
|---|---|
| `backend/src/main/resources/db/migration/V14__pharmacy_and_inventory.sql` | Evolución aditiva, claves foráneas, índices de historial, saldos no negativos, UUID únicos y permisos. Conserva datos previos. |
| `backend/src/main/java/com/vetmanager/inventory/Product.java` | Vista de producto, clasificación, estado, versión y totales calculados. |
| `ProductCategory.java` | Identidad y nombre de categoría. |
| `ProductPresentation.java` | Nombre, unidad y contenido informativo del envase. |
| `ProductBatch.java` | Lote, origen, caducidad, saldo exacto y versión. |
| `InventoryMovement.java` | Registro inmutable de delta, saldos, actor, lote y origen clínico. |
| `StockAdjustment.java` | Entrada validada para conteo con versión observada. |
| `Supplier.java` | Contactos, estado y versión del proveedor. |
| `StockAlert.java` | Aviso derivado de stock y fechas actuales. |
| `InventoryDtos.java` | Contratos de entrada/salida y Bean Validation: tamaños, UUID, decimales, fechas y contactos. |
| `InventoryException.java` | Error de dominio con estado HTTP, sin exponer SQL. |
| `InventoryRepository.java` | Consultas JDBC parametrizadas, bloqueos y persistencia del catálogo/libro de movimientos. Mantiene el patrón de los módulos clínicos existentes. |
| `InventoryStock.java` | Servicio transaccional de cantidades, FEFO, idempotencia, ajustes y consumo clínico. |
| `InventoryService.java` | Catálogo, versiones, unidades históricas, alertas y CSV. |
| `InventoryController.java` | Endpoints, validación, identidad de sesión y ProblemDetail. |
| `backend/src/main/java/com/vetmanager/security/SecurityConfig.java` | Autoriza cada grupo de rutas; exportación exige permiso específico. |
| `backend/src/main/java/com/vetmanager/users/RbacService.java` | Reserva los nuevos códigos de permiso usados por endpoints. |
| `backend/src/main/java/com/vetmanager/medical/PreventiveDtos.java` | Añade cantidad explícita de almacén opcional en contrato y obligatoria para lote propio. |
| `PreventiveRepository.java` | Devuelve ID de aplicación para enlazar su consumo. |
| `PreventiveService.java` | Integra aplicación y descuento, valida origen y mantiene orden de bloqueos. |
| `PreventiveController.java` | Traduce conflictos de inventario a errores HTTP clínicos. |
| `backend/src/test/java/com/vetmanager/inventory/InventoryIT.java` | Pruebas HTTP/MySQL con roles reales, concurrencia, precisión y reversión clínica. |

Las rutas abreviadas en una fila conservan el directorio de la fila completa anterior de su grupo (`inventory` o `medical`). Los modelos son registros de dominio/DTO, no entidades JPA duplicadas; las tablas compartidas siguen siendo la fuente única. JDBC facilita consultas agregadas y bloqueos explícitos, a cambio de mantener manualmente el mapeo SQL y Java.

| Archivo frontend | Responsabilidad |
|---|---|
| `frontend/src/app/services/inventory-api.ts` | Interfaces TypeScript y peticiones HTTP, cantidades como cadenas, descarga CSV. |
| `frontend/src/app/guards/inventory-guard.ts` | Protege navegación por permiso de lectura. |
| `frontend/src/app/features/inventory/inventory.ts` | Estado de pantalla, formularios, permisos y claves de reintento; no calcula stock autoritativo. |
| `inventory.html` | Catálogo, detalle, formularios, FEFO, ajustes, proveedores, alertas e historial, etiquetas y mensajes accesibles. |
| `inventory.scss` | Reutiliza estilos de paneles responsive de hospitalización. |
| `inventory.spec.ts` | Comprueba acciones según permisos y conservación de la versión de conteo. |
| `frontend/src/app/app.routes.ts` | Sustituye placeholder por carga diferida del módulo. |
| `frontend/src/app/layout/shell.ts` | Visibilidad del menú según permiso. |
| `frontend/src/app/services/preventive-api.ts` | Amplía contrato de aplicación con cantidad de almacén. |
| `frontend/src/app/features/preventive/preventive.ts` | Detecta lote propio y envía cantidad expresa. |
| `preventive.html` | Muestra campo de almacén con unidad base, separado de dosis. |

También se actualiza `docs/modules/vacunacion-y-desparasitacion.md` para explicar la nueva integración. Este documento describe las decisiones, ejemplos, límites y verificación de la fase 22.

## Verificación y decisiones a revisar

Las pruebas de integración usan un contenedor aislado MySQL 8.4 y migraciones Flyway reales; no modifican datos de la clínica. Cubren FEFO entre varios lotes, vencidos, permisos, precisión de seis decimales, reintentos, conflicto de clave reutilizada, conteos obsoletos, productos sin lote, ventas simultáneas y reversión de aplicación clínica sin saldo suficiente. La regresión ejecuta además los módulos anteriores. Los tests Angular verifican permisos y el conteo observado; el build comprueba plantillas y tipos. No sustituyen una revisión visual en navegador ni pruebas de carga.

Comandos: en `backend`, Java 21 y `mvn -Pmysql-it verify`; en `frontend`, `npm test` y `npm run build`.

Verificación del 5 de noviembre de 2026: compilación backend correcta; regresión Maven con 16 pruebas unitarias y 25 de integración sin fallos. Después de añadir la prueba clínica, se ejecutó nuevamente `verify -Dit.test=InventoryIT`: sus 4 pruebas de integración y las 16 unitarias pasaron. El conjunto queda en 42 pruebas backend distintas (16 unitarias y 26 de integración). Angular: 34 pruebas aprobadas y build de producción correcto. Evidencia local: `backend/target/phase22-verify.log`, `backend/target/phase22-clinical-verify.log`, `frontend/.angular/phase22-test.log` y `frontend/.angular/phase22-build.log`. La migración V14 se aplicó en los contenedores de prueba; no se ejecutó contra una base operativa ni se inventaron saldos iniciales.

Antes de ampliar el módulo, revisar: unidad base y fraccionamiento de cada producto, política del día de caducidad, apertura documentada de saldos, dispensación con receta, integración de administración hospitalaria, umbrales por almacén y rendimiento con catálogos grandes. Actualmente hay un almacén lógico; las alertas calculadas recorren productos y lotes, apropiado para el volumen inicial pero pendiente de optimización si crece. No hay notificaciones externas ni reservas de stock. No se avanza a la fase 23 sin autorización.
