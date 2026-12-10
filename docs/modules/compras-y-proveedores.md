# Fase 23 · Compras y proveedores

## Qué se implementó

El menú **Compras** permite administrar el mismo catálogo de proveedores utilizado por Inventario, crear y editar borradores con varios productos, enviar órdenes, recibir mercancía de forma parcial o total, devolver unidades de una recepción concreta y consultar el historial. Se conservan cantidades, costos, lotes, usuario responsable y fecha de cada hecho.

La orden expresa lo solicitado; la recepción expresa lo entregado físicamente. Crear, editar, enviar o cancelar una orden no modifica el almacén. Únicamente una recepción confirmada genera entradas, y una devolución confirmada genera salidas. Este límite evita registrar como disponible mercancía que todavía no llegó.

**Ejemplo ficticio:** se piden cinco unidades del producto A y dos del B. La primera entrega trae dos de A, lote L1, y las dos de B. La orden pasa a PARTIALLY_RECEIVED. Una segunda entrega de tres de A, lote L2, la deja RECEIVED. Si se devuelve una unidad de L1, la recepción original sigue diciendo que llegaron dos; se registra una devolución de una, se retira esa unidad del stock y la orden continúa recibida.

## Flujo en pantalla

1. En **Catálogo de proveedores**, buscar por nombre, filtrar activos/inactivos y navegar las páginas. Registrar nombre, teléfono, correo, dirección y motivo. La desactivación conserva compras y movimientos; se puede reactivar editando.
2. Pulsar **Nueva orden**, elegir proveedor activo, confirmar moneda y buscar productos activos por nombre o SKU. La búsqueda muestra hasta 50 coincidencias; refinar para encontrar otras.
3. Agregar cada producto una vez, capturar cantidad y costo acordado por unidad base y guardar. Se admite editar solamente DRAFT.
4. Abrir la orden y enviarla con motivo. SUBMITTED significa que se registró internamente su envío; no se manda correo ni se contacta automáticamente al proveedor.
5. En **Recibir mercancía**, agregar filas con línea de orden, cantidad físicamente recibida y costo real por unidad. Si controla lotes, indicar código y caducidad. Varias filas pueden corresponder al mismo producto y a diferentes lotes.
6. Confirmar. El servidor verifica que la suma no supere lo pendiente, crea o reutiliza los lotes compatibles, registra la recepción y actualiza el stock en una transacción.
7. En **Devolver a proveedor**, elegir la línea de recepción de origen, cantidad y motivo. El costo de la devolución se toma de la recepción; no puede sustituirse por otro valor.
8. Revisar historial de recepciones, devoluciones, movimientos relacionados y eventos. Ante un conflicto de versión, usar **Recargar orden y reiniciar captura** y revisar la entrega antes de capturarla otra vez.

Los costos y cantidades se dejan vacíos para su captura expresa. Cambiar el producto de una fila de recepción limpia lote, fecha, cantidad y costo anteriores. No se calcula ninguna dosis ni conversión de envases.

## Estados y reglas

```mermaid
stateDiagram-v2
 [*] --> DRAFT : Crear
 DRAFT --> DRAFT : Editar
 DRAFT --> SUBMITTED : Enviar
 DRAFT --> CANCELLED : Cancelar
 SUBMITTED --> PARTIALLY_RECEIVED : Recibir una parte
 SUBMITTED --> RECEIVED : Recibir todo
 SUBMITTED --> CANCELLED : Cancelar pendiente
 PARTIALLY_RECEIVED --> PARTIALLY_RECEIVED : Recibir otra parte
 PARTIALLY_RECEIVED --> RECEIVED : Completar entrega
 PARTIALLY_RECEIVED --> CANCELLED : Cancelar saldo pendiente
 RECEIVED --> RECEIVED : Devolver mercancía recibida
 PARTIALLY_RECEIVED --> PARTIALLY_RECEIVED : Devolver mercancía recibida
 CANCELLED --> CANCELLED : Devolver mercancía ya recibida
```

- Cada orden tiene un proveedor, una moneda y de 1 a 100 productos distintos. No mezcla unidades ni monedas.
- Al enviar, quedan fijas las líneas, cantidades y condiciones. Las recepciones conservan el costo real, que puede diferir del acordado.
- La cantidad recibida acumulada no excede la pedida. También se suman las filas de una misma petición antes de permitir excedentes; si falla cualquier fila, se revierte todo.
- Una línea puede repartirse entre varios lotes y recepciones. Producto, unidad y control de lote de la orden se contrastan con el catálogo actual para evitar reinterpretar cantidades.
- Los lotes con control requieren código y caducidad vigente. Un código propio existente se reutiliza solo si coincide su caducidad; nunca se sobrescribe. Un conflicto con lote externo se rechaza.
- Los productos sin control se reciben en el lote interno SIN_LOTE, sin código ni caducidad de usuario.
- Recepción y movimientos comparten confirmación. Se puede consultar el ID único de movimiento de cada línea recibida.
- La devolución no excede la cantidad recibida menos devoluciones anteriores y requiere saldo físico suficiente en ese lote. Si el producto ya se consumió o vendió, se rechaza sin guardar devolución.
- Una devolución física puede retirar lotes ya vencidos o productos inactivos. No es una venta ni un consumo clínico. En el libro de inventario se registra como DISPOSAL (baja física), con motivo de devolución de compra y relación única a su detalle de devolución.
- Las devoluciones no reabren pedidos ni descuentan el acumulado bruto recibido. Un reemplazo requiere una orden nueva; así se distingue entre entrega efectuada y saldo aún por entregar.
- Cancelar una orden parcial cancela solo lo pendiente, conserva recepciones y admite devolver lo que sí llegó. Una orden completamente recibida no se cancela: se devuelven sus mercancías si corresponde.
- No se borran órdenes enviadas, recepciones, devoluciones ni movimientos. Al editar un borrador se reemplazan sus líneas sin movimientos asociados; cada versión capturada permanece en los eventos.
- Proveedores inactivos no admiten nuevas órdenes, envíos ni recepciones. Sus órdenes y devoluciones siguen consultables. Para recibir una entrega pendiente hay que reactivar al proveedor; su desactivación no cancela órdenes automáticamente.

## Costos y precisión

Cantidad y costo unitario usan DECIMAL(18,6) en MySQL y BigDecimal en Java. La API los devuelve como cadenas para que JavaScript no redondee valores de almacén. Una **unidad base** es la unidad definida en Inventario: si un producto se controla en tabletas, cantidad y costo se capturan por tableta, aunque el proveedor entregue cajas.

Cada línea de orden conserva nombre, SKU, unidad y control de lote al pedirla. Cada recepción registra su costo de adquisición real; la devolución copia ese costo original. Los importes se obtienen multiplicando y sumando valores exactos, sin redondearlos silenciosamente a dos decimales:

- Solicitado: suma de cantidad pedida × costo acordado.
- Recibido bruto: suma de cantidad recibida × costo real.
- Devuelto: suma de cantidad devuelta × costo de su recepción.
- La diferencia entre recibido y devuelto se puede conciliar; no representa un pago ni un saldo de cuentas por pagar.

La moneda se captura como código de tres letras mayúsculas; MXN es el valor inicial del formulario y debe confirmarse. Se valida su formato, no un catálogo de monedas ISO. No hay conversión monetaria, impuestos, descuentos globales, fletes, valuación promedio del inventario, pagos al proveedor ni notas fiscales. Definir estas políticas antes de extender el alcance.

## Transacciones, concurrencia e idempotencia

Una **transacción** guarda todos los efectos o ninguno. Una recepción confirma encabezado, detalles, lotes nuevos, entradas, cantidades recibidas, estado y auditoría juntos. Lo mismo ocurre con devolución y retiro de stock.

Orden de bloqueo: usuario activo → orden existente → productos ordenados por ID → saldos por lote. Para órdenes nuevas no existe todavía una fila de orden que bloquear. Se adquieren los productos en orden común antes de generar movimientos, evitando que dos órdenes con productos en orden inverso se bloqueen mutuamente. Inventario mantiene sus validaciones y bloqueos propios. Se usa READ_COMMITTED.

Cada modificación de una orden existente requiere expectedVersion. La versión aumenta al editar, enviar, cancelar, recibir o devolver. Dos entregas basadas en la misma versión no se suman a ciegas: una confirma y la otra recibe 409 y debe revisar la orden actual.

Crear/editar orden, cambiar estado, recibir y devolver incluyen operationId UUID. Se conserva una huella SHA-256 del tipo, orden y solicitud serializada, junto al actor. Un reintento idéntico devuelve el detalle actual de la misma orden sin repetir efectos. La misma clave con datos u otro actor produce 409. Se verifica el reintento antes de rechazar por versión vieja, para recuperar confirmaciones cuya respuesta se perdió.

Angular conserva la clave y los datos tras un error, y renueva la clave cuando el usuario cambia datos o inicia una operación nueva. La recuperación funciona mientras se conserve la clave: recargar el navegador descarta la captura pendiente. Antes de volver a registrar una entrega tras una respuesta incierta, revisar el historial; no hay unicidad por número de remisión externo en esta fase. Cambiar la representación decimal, como 1 por 1.0, cambia la huella de la solicitud.

## Relaciones y esquema

```mermaid
erDiagram
 PROVEEDOR ||--o{ ORDEN_COMPRA : abastece
 ORDEN_COMPRA ||--|{ ORDEN_COMPRA_LINEA : solicita
 PRODUCTO ||--o{ ORDEN_COMPRA_LINEA : referencia
 ORDEN_COMPRA ||--o{ RECEPCION_COMPRA : recibe
 RECEPCION_COMPRA ||--|{ RECEPCION_COMPRA_LINEA : detalla
 ORDEN_COMPRA_LINEA ||--o{ RECEPCION_COMPRA_LINEA : satisface
 RECEPCION_COMPRA_LINEA ||--|| MOVIMIENTO_STOCK : entrada_unica
 LOTE ||--o{ MOVIMIENTO_STOCK : traza
 ORDEN_COMPRA ||--o{ DEVOLUCION_COMPRA : devuelve
 DEVOLUCION_COMPRA ||--|{ DEVOLUCION_COMPRA_LINEA : detalla
 RECEPCION_COMPRA_LINEA ||--o{ DEVOLUCION_COMPRA_LINEA : origen
 DEVOLUCION_COMPRA_LINEA ||--|| MOVIMIENTO_STOCK : salida_unica
 ORDEN_COMPRA ||--o{ COMPRA_EVENTO : audita
 USUARIO ||--o{ COMPRA_OPERACION : responsable
```

La relación de recepción con línea de orden es 1:N porque admite entregas parciales. Cada detalle recibido enlaza un movimiento único, cuyo lote identifica el producto físicamente recibido. Las claves compuestas de recepción/línea/orden impiden mezclar líneas de diferentes órdenes. El servicio comprueba además producto, lote y cantidades.

La devolución pertenece a una orden y sus líneas apuntan a recepciones de esa orden, comprobadas bajo bloqueo. Cada salida tiene su FK única a movimiento. Se conserva historial sin duplicar el catálogo. Las snapshots de nombre y unidad son deliberadas: una edición posterior de catálogo no debe alterar documentos históricos.

La migración V15 es aditiva y reutiliza proveedor, producto, lote, existencia y movimiento_stock de V14. No modifica migraciones aplicadas ni reconstruye compras a partir de entradas manuales anteriores. Incluye índices de proveedor/estado/orden, claves foráneas, unicidad y restricciones de cantidades positivas y recibida/devuelta dentro del máximo correspondiente. Los conteos acumulados se actualizan en la misma transacción que los detalles.

## API y permisos

Base: /api/v1/purchases. Todas las rutas usan autenticación JWT y validación de permiso en Spring Security; el guard y los botones Angular mejoran la experiencia, pero no sustituyen esa autorización.

| Permiso | Responsabilidad | Roles iniciales |
|---|---|---|
| PURCHASE_READ | Catálogo de proveedores, contexto, órdenes e historial | ADMIN, PHARMACIST |
| SUPPLIERS_WRITE | Alta, edición y baja lógica de proveedor | ADMIN, PHARMACIST |
| PURCHASE_WRITE | Borradores, envío y cancelación | ADMIN, PHARMACIST |
| PURCHASE_RECEIVE | Recepción e ingreso de stock derivado | ADMIN, PHARMACIST |
| PURCHASE_RETURN | Devolución y retiro de stock derivado | ADMIN, PHARMACIST |

Para navegar la pantalla se necesita PURCHASE_READ además del permiso de acción. Recibir no requiere un permiso adicional de entrada manual de inventario: el movimiento deriva de la recepción autorizada. Las cuentas existentes reciben permisos mediante los roles configurados; las asignaciones personalizadas se administran en RBAC. Las rutas de proveedores preexistentes de Inventario conservan INVENTORY_CATALOG como autorización; al restringir quién administra proveedores, revisar también esa capacidad compartida.

| Método y ruta | Uso |
|---|---|
| GET /context?q= | Proveedores y hasta 50 coincidencias de productos activos |
| GET /suppliers?q=&state=ALL&page=0 | Buscar proveedores por nombre y estado |
| GET /suppliers/{id} | Detalle de proveedor |
| POST /suppliers | Alta |
| PUT /suppliers/{id} | Edición o reactivación con versión y motivo |
| DELETE /suppliers/{id} | Baja lógica, cuerpo con expectedVersion y reason |
| GET /orders?q=&state=&supplierId=&page=0 | Historial por folio/proveedor, estado y proveedor |
| GET /orders/{id} | Líneas, recepciones, devoluciones, importes y eventos |
| POST /orders | Crear borrador |
| PUT /orders/{id} | Editar borrador |
| POST /orders/{id}/submit | Enviar internamente |
| POST /orders/{id}/cancel | Cancelar lo pendiente |
| POST /orders/{id}/receipts | Confirmar una entrega |
| POST /orders/{id}/returns | Devolver desde recepciones concretas |

Listados: páginas de 20 más una fila para saber si existe siguiente página. El detalle conserva todo el historial de esa orden. 401 indica falta de sesión, 403 falta de permiso, 422 datos inválidos, 404 orden inexistente y 409 conflicto de estado, versión, cantidad, lote o clave. Los errores usan ProblemDetail y las respuestas deshabilitan caché.

Ejemplo de recepción, IDs y cantidades ficticios:

```json
{
 "operationId":"074f019f-34f1-48f0-8a65-9c0759db489c",
 "expectedVersion":1,
 "reason":"Entrega revisada en almacén",
 "lines":[
  {"orderLineId":12,"quantity":"2","unitCost":"15.125","batchCode":"L-2027-A","expiresAt":"2027-05-01"}
 ]
}
```

## Archivos y responsabilidades

| Archivo | Explicación |
|---|---|
| backend/src/main/resources/db/migration/V15__purchases_and_receipts.sql | Orden, líneas, operaciones idempotentes, recepciones, devoluciones, eventos y permisos. Checks, FK e índices reales de MySQL. |
| backend/src/main/java/com/vetmanager/purchases/PurchaseDtos.java | Contratos: estados, entradas validadas, proyecciones, detalle e importes exactos. No duplica entidades de otros módulos. |
| backend/src/main/java/com/vetmanager/purchases/PurchaseRepository.java | SQL parametrizado, snapshots, bloqueos de orden, acumulados, historial y mapeo de datos. |
| backend/src/main/java/com/vetmanager/purchases/PurchaseService.java | Casos de uso transaccionales, estados, versiones, idempotencia, costos y coordinación con Inventario. |
| backend/src/main/java/com/vetmanager/purchases/PurchaseController.java | REST, identidad autenticada, Bean Validation, errores y caché. |
| backend/src/main/java/com/vetmanager/purchases/PurchaseError.java | Errores del dominio de compras con estado HTTP controlado. |
| backend/src/main/java/com/vetmanager/inventory/SupplierInput.java | Extrae el contrato validado de proveedor para compartirlo entre compras e inventario. |
| backend/src/main/java/com/vetmanager/inventory/SupplierDirectory.java | Fachada pública del catálogo único de proveedores; delega escrituras a su servicio existente con versión y auditoría. |
| backend/src/main/java/com/vetmanager/inventory/InventoryDtos.java | Retira el contrato de proveedor anidado; conserva los demás contratos. |
| backend/src/main/java/com/vetmanager/inventory/InventoryStock.java | Añade bloqueo ordenado de productos, recepción con lote compatible y devolución desde lote concreto. Reutiliza las reglas existentes de stock. |
| backend/src/main/java/com/vetmanager/security/SecurityConfig.java | Reglas de permiso por método/ruta; deniega rutas no previstas. |
| backend/src/main/java/com/vetmanager/users/RbacService.java | Protege los nuevos códigos de permiso que utiliza el backend. |
| backend/src/test/java/com/vetmanager/purchases/PurchaseIT.java | Pruebas HTTP y MySQL real de compras, proveedores, concurrencia, precisión y reversión. |
| frontend/src/app/services/purchase-api.ts | Interfaces TypeScript y cliente HTTP; separa datos de transporte de la presentación. |
| frontend/src/app/guards/purchase-guard.ts | Sincroniza identidad y controla acceso a la ruta. |
| frontend/src/app/features/purchases/purchases.ts | Estado de formularios, permisos, capturas explícitas, claves de reintento y recarga. El servidor decide stock e importes. |
| frontend/src/app/features/purchases/purchases.html | Tablas, filtros, borradores, entregas, devoluciones, catálogo y trazabilidad, con formularios Angular Material. |
| frontend/src/app/features/purchases/purchases.scss | Reutiliza estilo responsive de paneles; añade tabla con desplazamiento horizontal sin romper el ancho móvil. |
| frontend/src/app/features/purchases/purchases.spec.ts | Permisos visuales, captura vacía, limpieza al cambiar línea y reintentos conservando clave/versión. |
| frontend/src/app/app.routes.ts | Carga diferida de Compras y protección de navegación. |
| frontend/src/app/layout/navigation.ts | Nuevo destino Compras dentro de Operación. |
| frontend/src/app/layout/shell.ts | Muestra ese destino solo con permiso de lectura. |
| docs/modules/compras-y-proveedores.md | Este documento: uso, reglas, decisiones, modelo, API y resultados. |
| docs/modules/farmacia-e-inventario.md | Añade la referencia a la integración de recepciones/devoluciones de esta fase. |

Se continúa el patrón JDBC de los módulos clínicos e inventario existentes: facilita bloqueos y consultas agregadas explícitas. La desventaja es mantener el mapeo SQL/Java manualmente; se verifica contra MySQL, en vez de asumir que una base en memoria se comporta igual. Las fachadas públicas permiten coordinar sin importar repositorios internos del módulo de Inventario.

## Pruebas y límites

Las pruebas de integración cubren órdenes con varios productos, ausencia de stock al guardar/enviar, recepción parcial/total, costo real distinto del acordado, producto sin lote, devolución con costo de origen, idempotencia, exceso de recepción, reversión de recepción completa, rechazo de caducidad vencida y de caducidad incompatible, conflicto entre recepciones simultáneas, devolución sin saldo físico, edición de borrador, cancelación parcial, conservación del historial, proveedores y autorización.

Comandos en Java 21: mvn -Pmysql-it verify desde backend; npm test y npm run build desde frontend. MySQL se ejecuta en contenedores aislados de prueba. No se aplica la migración contra una base operativa como parte de estos checks.

Verificación del 5 de noviembre de 2026: Maven verify correcto con 16 pruebas unitarias y 30 de integración (46 en total, incluidas las cuatro de Compras), sin fallos ni omisiones. Angular: 37 pruebas aprobadas; build de producción correcto. La migración V15 se verificó junto con las 14 anteriores en MySQL 8.4. Durante el desarrollo se corrigió la declaración de los checks de cantidades comparadas: en MySQL requieren restricciones de tabla. Evidencia local: backend/target/phase23-verify.log, frontend/.angular/phase23-test.log y frontend/.angular/phase23-build.log.

Pendiente de revisión con la clínica: moneda y políticas de costos/impuestos/flete, documentos comerciales de proveedor, recuperación de capturas tras recargar, posible referencia única por remisión, sustituciones de productos y reemplazos, aprobación de compra por importe, múltiples almacenes y conciliación financiera. El catálogo compartido de proveedores se carga en memoria para filtrar y el detalle devuelve su historial completo: valorar paginación adicional con volúmenes altos. No se ha realizado validación visual manual en navegador ni prueba de carga en esta fase. No se avanza a la fase 24 sin autorización.
