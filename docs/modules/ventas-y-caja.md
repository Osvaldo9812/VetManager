# Fase 24 · Ventas y caja

## Resultado y recorrido

La fase 25 incorpora [Facturación electrónica México](facturacion-electronica-mexico.md) mediante una integración desacoplada y un proveedor local de pruebas sin validez fiscal. No cambia ventas ni pagos históricos y no convierte un reembolso comercial en cancelación fiscal automática.

Se implementan **Ventas** y **Caja** en el menú Operación. El punto de venta reúne productos, servicios, carrito, descuentos autorizados, propietario, mascota, pagos divididos, comprobante interno e historial. Caja permite abrir el turno, consultar su corte, registrar ingresos/retiros, contar el efectivo y cerrar con diferencia justificada.

Ejemplo ficticio: dos unidades a 10.25 dan 20.50. Un descuento de línea de 0.50 deja 20.00. El cliente paga 10.00 en efectivo y 10.00 con tarjeta. Si entrega 20.00 en efectivo, el cambio es 10.00; caja aumenta solo 10.00, no 20.00. Si el fondo inicial era 100.00, el efectivo esperado queda en 110.00. Una reversa total devuelve 10.00 por cada método original. Si se recibe físicamente una unidad apta, solo esa unidad vuelve al lote de origen.

El alcance respeta RN-07 a RN-11. La solicitud de esta fase amplía explícitamente el cobro de un único método de RF-18 a **pagos divididos**. Se documenta aquí esa ampliación sin reescribir la documentación aprobada. La reversa sigue siendo total y única por venta, como establece RN-10.

## Preparación inicial

1. Un usuario con SALE_CONFIG establece precios de venta para los productos de Inventario y registra servicios con código único, nombre y precio. El costo de adquisición de Compras no se utiliza como precio de venta.
2. Un usuario con CASH_ADMIN registra las cajas físicas disponibles. No se crea una caja real ni se inventa un fondo inicial por defecto.
3. Se proporcionan tres métodos: efectivo, tarjeta y transferencia. Administración puede modificar su etiqueta y disponibilidad, conservando código y naturaleza de efectivo.
4. Configurar VET_SALES_CURRENCY, cuyo valor inicial es MXN. Los importes admiten dos decimales. Es una única moneda operativa por instalación en esta fase, no una implementación multimoneda.
5. El cajero abre su turno en una caja activa, con el efectivo inicial contado. Un cajero y una caja física solo pueden participar en un turno abierto a la vez.

No se modifican existencias al configurar precios, abrir caja o preparar una venta.

## Proceso de venta

1. Buscar productos por nombre/SKU y servicios por nombre/código. Los catálogos muestran hasta 50 coincidencias por búsqueda; refinar cuando corresponda.
2. Crear una venta o agregar conceptos al carrito. Cada producto/servicio se agrupa en una sola línea. Cantidad en unidad base de almacén, con hasta seis decimales; precio por esa misma unidad.
3. Seleccionar un propietario y, opcionalmente, una mascota de su responsabilidad vigente. Se permite cliente de mostrador sin paciente. La consulta comercial expone solo identidades y nombres, no el expediente clínico.
4. Introducir descuentos monetarios por línea y motivo. No se aceptan descuentos superiores al importe de la línea; se exige SALE_DISCOUNT. No hay descuento porcentual ni un límite administrativo adicional por importe en esta fase.
5. Guardar la venta pendiente. El servidor obtiene precios del catálogo y calcula importes; el cliente no puede imponer un precio ni un total mediante el DTO. La pantalla muestra el total autoritativo después de guardar.
6. Agregar uno o varios pagos. Solo puede haber un pago por método en cada venta; para fraccionar con el mismo método se agrupa su importe. La suma debe coincidir exactamente con el total.
7. Para efectivo, indicar importe neto y dinero entregado. El servidor calcula el cambio. Para tarjeta/transferencia, capturar un folio de autorización o referencia; no capturar números completos de tarjeta.
8. Confirmar con un turno propio abierto. El servidor verifica venta pendiente, versión, turno, propietario/paciente, productos, servicios, receta cuando corresponda, caducidad, FEFO y saldo.
9. Venta, asignaciones por lote, salidas, pagos, libro de caja y auditoría se confirman juntos. Si algo falla, la venta queda pendiente sin cobro ni descuento de stock. El stock no se reserva mientras la venta está pendiente.
10. Consultar o imprimir el comprobante interno con estado, conceptos, precios conservados, descuentos, total, pagos, efectivo entregado/cambio y lotes.

Una venta pagada no se edita ni cancela directamente. Se conserva la instantánea de precios y conceptos incluso si cambia el catálogo. Una pendiente conserva su cotización al cobrar; editarla vuelve a obtener precios vigentes. Un servicio inactivo o un producto cuya unidad haya cambiado obliga a revisar la venta antes de confirmar.

Una venta con total cero puede confirmarse con lista de pagos vacía y turno abierto. No se crea un pago ficticio de cero; la salida de producto, confirmación y auditoría siguen ocurriendo. No se permite pagar de más ni quedar a crédito.

### Productos que requieren receta

El cobro exige SALE_DISPENSE, paciente asociado, referencia de receta y marca de revisión manual. El cajero que confirma asume esa verificación; se conserva la referencia y la captura en los eventos.

Esta es una verificación humana documentada, válida para referencias internas o externas. No se enlaza ni coteja automáticamente el medicamento con el contenido del módulo Recetas, no se interpreta la dosis ni se impone un límite de dispensación por receta. Revisar con la clínica si necesita una integración estructurada o restricciones adicionales antes de usar ese flujo. No se recomiendan tratamientos.

## Caja, pagos y corte

**CashRegister** representa la caja física; **CashSession** es el turno personal del cajero en esa caja. **CashMovement** es una entrada inmutable del libro de movimientos. **Payment** conserva cada pago asociado a la venta y al turno. **PaymentMethod** identifica cómo se registró.

El efectivo esperado es:

**fondo inicial + cobros netos en efectivo − reembolsos en efectivo + ingresos manuales − retiros manuales.**

Los pagos de tarjeta y transferencia se muestran por separado, con cobros, reembolsos y neto. No inflan el efectivo esperado. Los reembolsos de una venta anterior pueden producir un neto no efectivo negativo en un turno posterior; es una operación de ese turno, no una modificación del anterior.

Los ingresos y retiros manuales requieren CASH_MOVE y motivo. No permiten que el efectivo esperado quede negativo. El efectivo físico puede diferir de lo registrado: para eso existe el arqueo.

Al cerrar:

- El usuario opera solamente su propio turno abierto, incluso siendo administrador.
- Envía la versión observada y el importe contado.
- El servidor vuelve a calcular el esperado a partir de movimientos confirmados.
- Una diferencia exige explicación y se conserva como contado menos esperado.
- Si entró un cobro o movimiento después de cargar el corte, la versión cambió: se devuelve 409 para recargar y revisar.
- El cierre y el cobro usan el mismo bloqueo del turno. No puede confirmarse un pago después de que el cierre haya ganado la carrera.
- El turno cerrado conserva fondo, esperado, contado, diferencia, motivo y fechas; no tiene endpoint de reapertura o edición.

CASH_READ muestra turnos propios; CASH_ADMIN permite consultar los de otros cajeros. Esto no autoriza a operar turnos ajenos. Desactivar una caja impide nuevas aperturas, pero permite terminar sus turnos existentes.

## Reversas y devolución física

Una venta PAID admite una reversa total única. Requiere SALE_REFUND, motivo, turno propio abierto y versión vigente. Puede efectuarse en un turno posterior al del cobro. El reembolso conserva el vínculo a cada pago original, devuelve exactamente sus importes y utiliza los mismos métodos, aunque un método se haya desactivado para nuevos cobros.

Para un reembolso en efectivo debe existir efectivo esperado suficiente en el turno actual. Si falta, la operación completa se rechaza. No se convierte un pago de tarjeta en devolución de efectivo.

La devolución física se captura por asignación original de lote:

- Cantidad recibida físicamente, positiva y no superior a la cantidad vendida de ese lote.
- Cantidad a reintegrar, entre cero y lo recibido.
- Confirmación expresa de aptitud cuando se reintegra algo.

Se admiten reembolso sin mercancía y mercancía recibida que no vuelve al stock. Solo lo apto indicado genera una entrada al lote original. Inventario rechaza reintegros de lotes vencidos y productos inactivos. Si un reintegro es inválido, tampoco se confirma el reembolso; el usuario debe registrar correctamente lo recibido y no apto, o retirar la fila si no hubo devolución física.

Una misma salida no se devuelve dos veces. La operación no borra salidas originales ni edita pagos, y conserva las cantidades recibidas/reintegradas y el nuevo movimiento. Las devoluciones parciales monetarias quedan fuera del alcance aprobado: una reversa financiera siempre es total.

## Precisión, transacciones e idempotencia

Dinero: DECIMAL(14,2) en MySQL y BigDecimal en Java. Cantidades: DECIMAL(18,6). La multiplicación cantidad × precio se redondea por línea a dos decimales con HALF_UP; después se resta el descuento monetario y se suman las líneas. Se valida desbordamiento antes de persistir. La API devuelve decimales como cadenas; Angular los conserva así y no utiliza aritmética binaria para decidir importes.

Una **transacción** confirma todos sus cambios o los revierte. El orden de bloqueos es usuario activo → venta existente → turno → productos por ID → servicios por ID → saldos. Guardar una pendiente no bloquea un turno. Abrir un turno bloquea usuario y caja; existen además índices únicos sobre cajero/caja abiertos mediante columnas generadas. Las operaciones usan READ_COMMITTED y bloqueos FOR UPDATE.

Se usan versiones para edición de pendientes, cobro, reversa, cierre y movimiento manual. Pagada/reembolsada son estados protegidos: una segunda clave de cobro tampoco permite pagar otra vez una venta cerrada.

Los comandos operativos tienen operationId UUID. pos_operacion conserva actor, tipo, recurso y huella SHA-256 de la petición. Repetir exactamente clave y datos devuelve el mismo recurso, sin duplicar pagos, stock o caja. Cambiar el recurso, actor o datos con esa clave devuelve 409. La consulta de reintento se hace antes de validar la versión anterior.

Angular conserva clave y captura tras un error y genera una nueva clave al cambiar datos. No recupera formularios pendientes después de cerrar/recargar el navegador. Si una respuesta se perdió, revisar el historial antes de capturar otra venta con clave nueva. Los eventos y operaciones no se purgan automáticamente.

## Estados

~~~mermaid
stateDiagram-v2
 [*] --> PENDING : Guardar carrito
 PENDING --> PENDING : Editar y recalcular
 PENDING --> PAID : Confirmar pagos y stock
 PENDING --> CANCELLED : Cancelar con motivo
 PAID --> REFUNDED : Reversa total única
~~~

~~~mermaid
sequenceDiagram
 participant U as Cajero
 participant S as Ventas
 participant C as Caja
 participant I as Inventario
 participant DB as MySQL
 U->>S: Venta, versión, turno, pagos y UUID
 S->>DB: Iniciar transacción y bloquear usuario/venta
 S->>C: Bloquear turno propio abierto
 S->>I: Bloquear productos; retirar stock FEFO
 I->>DB: Movimientos y saldos por lote
 S->>C: Validar suma, registrar pagos y libro
 C->>DB: Pagos, movimientos y versión de turno
 S->>DB: Confirmar venta, clave y auditoría
 DB-->>U: Confirmación; cualquier fallo revierte todo
~~~

~~~mermaid
erDiagram
 VENTA ||--|{ VENTA_LINEA : conceptos
 PRODUCTO o|--o{ VENTA_LINEA : producto
 SERVICIO_VENTA o|--o{ VENTA_LINEA : servicio
 VENTA_LINEA ||--o{ VENTA_SALIDA : distribuye_lotes
 MOVIMIENTO_STOCK ||--o| VENTA_SALIDA : salida_unica
 VENTA ||--o{ PAGO : pagos_divididos
 METODO_PAGO ||--o{ PAGO : metodo
 CAJA ||--o{ TURNO_CAJA : turnos
 USUARIO ||--o{ TURNO_CAJA : cajero
 TURNO_CAJA ||--o{ PAGO : cobra
 TURNO_CAJA ||--o{ MOVIMIENTO_CAJA : libro
 VENTA ||--o| REEMBOLSO : reversa_unica
 REEMBOLSO ||--o{ REEMBOLSO_PAGO : revierte_pagos
 PAGO ||--o| REEMBOLSO_PAGO : original
 REEMBOLSO ||--o{ DEVOLUCION_VENTA : fisica
 VENTA_SALIDA ||--o| DEVOLUCION_VENTA : origen
~~~

## Permisos y API

| Permiso | Uso | Roles iniciales |
|---|---|---|
| SALE_READ | Catálogo comercial, clientes mínimos e historial | ADMIN, CASHIER, RECEPTIONIST |
| SALE_WRITE | Preparar, editar y cancelar pendientes | ADMIN, CASHIER, RECEPTIONIST |
| SALE_PAY | Confirmar cobro y stock | ADMIN, CASHIER |
| SALE_DISCOUNT | Descuentos con motivo | ADMIN, CASHIER |
| SALE_DISPENSE | Verificación manual de receta al cobrar | ADMIN, CASHIER |
| SALE_REFUND | Reversa total | ADMIN, CASHIER |
| SALE_CONFIG | Precios y servicios | ADMIN |
| CASH_READ | Contexto, turnos propios y cortes | ADMIN, CASHIER |
| CASH_OPERATE | Apertura y cierre de turno propio | ADMIN, CASHIER |
| CASH_MOVE | Ingreso/retiro manual propio | ADMIN, CASHIER |
| CASH_ADMIN | Configurar cajas/métodos y consultar otros cortes | ADMIN |

Los permisos se verifican por endpoint en Spring Security. Los guards y botones no sustituyen la seguridad del servidor. Las asignaciones se pueden ajustar en RBAC; revisar qué personal puede conceder descuentos, dispensar y reembolsar. No se requiere permiso de movimientos manuales de Inventario para el stock derivado de una venta autorizada.

Base /api/v1:

| Método y ruta | Función |
|---|---|
| GET /sales/context?q= | Productos/precios, servicios, métodos y turno propio |
| GET /sales/customers?q= | Hasta 50 propietarios activos, solo ID/nombre |
| GET /sales/customers/{id}/pets | Mascotas activas del responsable vigente |
| GET /sales?q=&state=&page=0 | Ventas por folio/cliente y estado |
| GET /sales/{id} | Comprobante, líneas, pagos, lotes, reversa y eventos |
| POST /sales, PUT /sales/{id} | Crear/editar pendiente |
| POST /sales/{id}/checkout | Cobro transaccional |
| POST /sales/{id}/cancel | Cancelación pendiente |
| POST /sales/{id}/refund | Reversa total y devolución explícita |
| PUT /sales/products/{id}/price | Precio comercial, separado de costo de compra |
| POST /sales/services, PUT /sales/services/{id} | Catálogo de servicios |
| GET /cash/context | Cajas, métodos y turno actual |
| GET /cash/sessions?page=0 | Historial propio o global según permiso |
| GET /cash/sessions/{id} | Corte y libro del turno |
| POST /cash/sessions | Abrir |
| POST /cash/sessions/{id}/close | Arqueo y cierre |
| POST /cash/sessions/{id}/movements | Ingreso/retiro manual |
| POST /cash/registers, PUT /cash/registers/{id} | Configurar caja |
| PUT /cash/methods/{id} | Nombre y disponibilidad del método |

Listados paginados: 20 registros y uno adicional para saber si existe página siguiente. El detalle de venta/turno devuelve todo su historial. 401: sin sesión; 403: falta de permiso o turno ajeno; 404: recurso no disponible; 422: datos, importes o suma inválidos; 409: estado, stock, versión o clave en conflicto. Respuestas sin caché y errores ProblemDetail.

Ejemplo ficticio de cobro dividido, total de venta previamente guardado de 20.00:

~~~json
{
 "operationId":"4b627fe7-ce94-43dc-a744-e26e713966fc",
 "expectedVersion":0,
 "sessionId":3,
 "payments":[
  {"methodId":1,"amount":"10.00","tendered":"20.00"},
  {"methodId":2,"amount":"10.00","reference":"AUTORIZACION-FICTICIA"}
 ]
}
~~~

Los IDs de métodos deben obtenerse del contexto, no asumirse en clientes reales.

## Archivos backend

Todos los nuevos modelos son registros de dominio/proyección, no entidades JPA duplicadas. Se continúa JDBC para agregados y bloqueos explícitos como en Inventario y Compras. Spring gestiona las transacciones; MySQL conserva FK, CHECK e índices. La desventaja es mantener a mano el mapeo SQL/Java, cubierto por pruebas reales de MySQL.

| Archivo | Contenido y función |
|---|---|
| backend/src/main/resources/db/migration/V16__sales_and_cash.sql | Cajas, métodos, turnos, precios, servicios, ventas/líneas, salidas, pagos, reversas, devoluciones, libro, claves y eventos. Incluye unicidades de turno, pago por método y reversa por venta. Es aditiva; no altera migraciones anteriores. |
| backend/src/main/resources/application.yml | Añade vet.sales.currency mediante VET_SALES_CURRENCY, valor inicial MXN. |
| backend/src/main/java/com/vetmanager/sales/Sale.java | Identidad, estado, cliente/paciente, moneda, total, versión y fechas. |
| backend/src/main/java/com/vetmanager/sales/SaleItem.java | Instantánea de concepto, cantidad, precio, descuento y referencia de receta. |
| backend/src/main/java/com/vetmanager/sales/Refund.java | Identidad de reversa, turno, motivo, responsable y fecha. |
| backend/src/main/java/com/vetmanager/sales/SaleDtos.java | Contratos validados de carrito, cobro, devolución, catálogos, asignaciones y detalle. |
| backend/src/main/java/com/vetmanager/sales/SaleRepository.java | Consultas parametrizadas, snapshots, bloqueos, salidas por lote, reversas y eventos. |
| backend/src/main/java/com/vetmanager/sales/SaleService.java | Coordina precios, descuentos, estados, cliente/paciente, stock, pagos y reversas en una transacción. |
| backend/src/main/java/com/vetmanager/sales/SaleController.java | REST y validación; obtiene identidad y permisos del usuario autenticado. |
| backend/src/main/java/com/vetmanager/sales/Money.java | Precisión, límites y redondeo único de dinero. |
| backend/src/main/java/com/vetmanager/sales/PosOperations.java | Libro de idempotencia y auditoría común para los comandos de ventas/caja; no guarda tokens. |
| backend/src/main/java/com/vetmanager/sales/PosError.java | Error de dominio con estado HTTP controlado. |
| backend/src/main/java/com/vetmanager/cash/CashRegister.java | Caja física, estado y versión de configuración. |
| backend/src/main/java/com/vetmanager/cash/CashSession.java | Turno personal, fondo, contado, esperado al cierre, diferencia y fechas. |
| backend/src/main/java/com/vetmanager/cash/CashMovement.java | Entrada inmutable del libro, método, importe firmado y referencia de pago/reembolso. |
| backend/src/main/java/com/vetmanager/cash/Payment.java | Pago, método e importe conservados, efectivo entregado, cambio y referencia. |
| backend/src/main/java/com/vetmanager/cash/PaymentMethod.java | Identidad estable del medio, disponibilidad y naturaleza de efectivo. |
| backend/src/main/java/com/vetmanager/cash/CashDtos.java | Apertura, cierre, ingreso/retiro, pago dividido, configuración y corte. |
| backend/src/main/java/com/vetmanager/cash/CashRepository.java | Persistencia de caja, pagos y libro, agregados por método y bloqueos de turno. |
| backend/src/main/java/com/vetmanager/cash/CashService.java | Fachada de caja para Ventas: turno propio, captura, reembolso y arqueo. Conserva la titularidad de pagos. |
| backend/src/main/java/com/vetmanager/cash/CashController.java | Rutas de caja, alcance propio/global de lectura y traducción de errores. |
| backend/src/main/java/com/vetmanager/inventory/InventoryStock.java | Añade reintegro de venta al lote original con validación de caducidad y saldo. Las salidas usan el servicio FEFO existente. |
| backend/src/main/java/com/vetmanager/security/SecurityConfig.java | Permisos por método y ruta, denegación de rutas no previstas. |
| backend/src/main/java/com/vetmanager/users/RbacService.java | Reserva los nuevos permisos usados por el sistema. |
| backend/src/test/java/com/vetmanager/sales/MoneyTest.java | Redondeo de cantidades fraccionarias, precisión y desbordamiento. |
| backend/src/test/java/com/vetmanager/sales/SalesIT.java | Pruebas HTTP con autenticación real, Flyway y MySQL aislado. |

Las fachadas públicas permiten que Ventas coordine Caja e Inventario sin importar sus repositorios internos. Los pagos y el libro no se pueden modificar desde un endpoint genérico. Las correcciones se expresan como eventos y movimientos nuevos.

## Archivos frontend y documentación

| Archivo | Contenido y función |
|---|---|
| frontend/src/app/services/pos-api.ts | Interfaces y HTTP de ventas/caja; preserva cantidades e importes como cadenas. |
| frontend/src/app/guards/pos-guard.ts | Selecciona SALE_READ o CASH_READ según la ruta y sincroniza identidad. |
| frontend/src/app/features/sales/sales.ts | Carrito, edición pendiente, catálogo, clientes, pagos, devolución, permisos y claves de reintento. |
| frontend/src/app/features/sales/sales.html | Formularios Material, comprobante, pagos divididos, lotes, reversa e historial. |
| frontend/src/app/features/sales/sales.scss | Estilos responsive de paneles/tablas y ocultación de controles al imprimir. |
| frontend/src/app/features/sales/sales.spec.ts | Lectura sin escritura, reintento de cobro conservando datos y captura explícita de devolución. |
| frontend/src/app/features/cash/cash.ts | Apertura, corte, conteo, movimientos, configuración e historial de turnos. |
| frontend/src/app/features/cash/cash.html | Pantalla de caja y conciliación por método; distingue conteo y esperado. Reutiliza SCSS de Ventas. |
| frontend/src/app/features/cash/cash.spec.ts | Turno ajeno en interfaz y conservación del conteo/versionado ante conflicto. |
| frontend/src/app/app.routes.ts | Sustituye placeholders de ventas/caja por carga diferida protegida. |
| frontend/src/app/layout/shell.ts | Filtra ambos destinos con sus permisos. |
| docs/modules/ventas-y-caja.md | Este documento, sus reglas, uso, decisiones y evidencia de pruebas. |
| docs/modules/farmacia-e-inventario.md | Referencia a la integración de ventas, FEFO y reintegros. |

Los componentes mantienen etiquetas, leyendas de formulario, mensajes role=alert, avisos aria-live y tablas con caption/encabezados. Las tablas se desplazan horizontalmente en anchos pequeños. No se afirma una revisión visual manual ni una auditoría completa de accesibilidad.

## Pruebas y límites operativos

Las pruebas comprueban: pagos divididos y cambio neto; no duplicación al reintentar; stock sin cambios mientras está pendiente; reversa total única; reintegro parcial físico; diferencias con motivo; venta cerrada inmutable; falta de saldo; lote vencido; suma de pago incorrecta con reversión de stock; dos ventas simultáneas de la última unidad; turno ajeno; apertura duplicada; servicios; descuentos sin permiso; movimientos manuales; cierre obsoleto; carrera entre cobro/cierre; y rechazo de reintegro vencido sin confirmar el reembolso.

Se ejecuta mvn -Pmysql-it verify con Java 21 desde backend y npm test / npm run build desde frontend. MySQL 8.4 se usa en contenedores de prueba con migraciones reales. La V16 no se aplica a una base operativa como parte de esta verificación.

Verificación del 5 de noviembre de 2026: Maven verify correcto, 18 pruebas unitarias y 36 de integración (54 en total), sin fallos ni omisiones. Las seis pruebas de SalesIT incluyen concurrencia y reversión contra MySQL. Angular: 42 pruebas aprobadas y build de producción correcto. Evidencia local: backend/target/phase24-verify.log, frontend/.angular/phase24-test.log y frontend/.angular/phase24-build.log. No se ejecutaron pruebas visuales manuales en navegador ni de terminal bancaria.

Los pagos de tarjeta/transferencia y sus reembolsos son **registros manuales** de operaciones realizadas fuera de VetManager, con referencia, no una integración con terminal bancaria o pasarela. No se contactan procesadores, no se almacenan PAN/CVV ni se emite factura fiscal. Revisar impuestos, cargos, comprobantes fiscales, integración bancaria, límites de descuentos y estructuración de recetas antes de ampliarlos.

La moneda se configura antes de operar. Cerrar turnos y resolver ventas pendientes antes de cambiarla: no se convierten importes históricos ni se aceptan operaciones cuya moneda difiere de la configuración actual. Con volumen alto, valorar paginar los movimientos/eventos de cada detalle y mejorar búsquedas. Los reintentos tras un interbloqueo deben conservar la misma clave; no se implementa un reintento automático del servidor ni persistencia del formulario en el navegador.

No se avanza a la fase 25 sin autorización.
