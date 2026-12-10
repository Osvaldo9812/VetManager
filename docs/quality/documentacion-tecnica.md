# Fase 28 · Validaciones, integridad y concurrencia

## Organización de las reglas

La API sigue siendo la autoridad. Angular ofrece feedback antes de enviar; Bean Validation valida estructura/rangos; los servicios validan contexto bajo transacción; MySQL impide referencias/estados estructurales incompatibles. Un botón oculto, un selector de disponibilidad y una validación hecha antes de bloquear no sustituyen estas defensas.

No se trasladan todas las reglas a una clase gigante. Las condiciones comunes están en common.validation y las reglas de pacientes, estados clínicos, lotes, caja y fiscalidad siguen en sus módulos. Se conservan mensajes y tipos de excepción existentes usando proveedores de error (`Supplier`): la misma comprobación de versión puede producir el error propio de compra, receta o cirugía.

```mermaid
flowchart LR
 UI[Angular: DecimalValidator y formularios] --> DTO[Bean Validation: DTO y anotaciones compuestas]
 DTO --> S[Servicio: acceso, estado y contexto]
 S --> T[Transacción y bloqueos ordenados]
 T --> DB[(MySQL: FK / UNIQUE / CHECK)]
 S --> E[ProblemDetail seguro]
 T --> E
 DB --> E
```

### Decimales

- Importe: hasta 12 enteros y 2 decimales, mayor o igual a cero. Importe positivo: al menos 0.01.
- Cantidad positiva: hasta 12 enteros y 6 decimales, al menos 0.000001.
- Decimal no negativo de seis posiciones: mínimo cero, para mínimos de stock, conteos, reintegros y costos unitarios con esa precisión.
- Dinero se calcula con BigDecimal. Se conserva redondeo HALF_UP por línea en Money; no se usan floats para los totales de ventas.
- Dosis, signos vitales y pesos conservan sus validaciones clínicas específicas. Compartir un formato técnico no convierte un costo, un volumen y una dosis en la misma magnitud.

Las cuatro anotaciones compuestas reúnen @NotNull, @DecimalMin y @Digits mediante @Constraint, sin validador duplicado de Bean Validation. DecimalRules provee la misma guarda para llamadas del servicio. El contrato JSON de pruebas contiene 22 valores canónicos usados por Java y Angular. La interfaz exige formato decimal simple; no acepta notación científica, comas o símbolos monetarios. Ese formato de escritura no cambia la exactitud matemática del JSON recibido por la API.

Angular usa NG_VALIDATORS: una cantidad cero invalida ngForm donde se exige positiva, mientras que un fondo inicial, un descuento o un conteo cero siguen permitidos. Los errores Material explican el formato. El validador no sustituye comprobaciones de contexto como que el efectivo entregado cubra el pago o que una devolución no supere lo vendido.

### Estados y versiones

Se mantienen los grafos de agenda, cirugía, compras, laboratorio y los estados terminales de ventas/caja. BusinessRules.version comparte la comprobación de versión obsoleta, sin unificar estados de dominios diferentes. Los @Version de JPA y los WHERE version=? del SQL siguen operativos.

Un conflicto de concurrencia devuelve 409 y requiere recargar. No hay un retry global de escrituras: repetir un cobro sin conservar su clave sería peligroso. Con la misma clave y payload, los servicios recuperan el resultado confirmado; con datos diferentes rechazan el uso de la clave.

### Transacciones y orden de bloqueos

- Agenda: lock del veterinario, después paciente/cita. En reasignaciones se bloquean profesionales por ID ordenado. Se consultan todos los intervalos activos del profesional, incluyendo otras sedes.
- Venta/pago: actor → venta → turno → productos ordenados → saldos/lotes. Todos los efectos de cobro, salida y estado se confirman o revierten juntos.
- Inventario/compras: actor → producto/orden y productos ordenados → saldo. La recepción actualiza inventario dentro de la transacción de compra; el borrador no.
- Hospitalización: paciente y jaula; unicidad de ocupación vigente como defensa adicional.
- Apertura de caja: actor → sucursal → caja. Desactivar sede bloquea la misma fila de sucursal antes de comprobar turnos. Evita que una autorización leída antes de la desactivación permita abrir posteriormente.
- Fiscalidad/correo: se conserva la reserva persistente antes del I/O externo. No se mantiene una transacción MySQL abierta durante llamadas a un proveedor. Un resultado incierto no equivale a un fallo que pueda repetirse a ciegas.

Los locks sobre sucursal se incorporan al flujo de apertura/desactivación, no a todas las operaciones: no se serializa innecesariamente todo el trabajo de una sede.

### Un reloj coherente para la cola

El productor de notificaciones usaba Instant.now() de la JVM y el consumidor comparaba fechas con UTC_TIMESTAMP(6) de MySQL. Las pruebas detectaron avisos recién generados que seguían QUEUED al procesar inmediatamente. Ahora NotificationRepository.now() obtiene la hora UTC de MySQL y NotificationWorker la usa al generar y comprobar elegibilidad. La misma fuente temporal elimina ese desfase productor/consumidor. Los orígenes clínicos conservan sus fechas explícitas y la conversión a la zona de la clínica.

## Clasificación global de errores

| Caso | Respuesta |
| --- | --- |
| Entrada inválida en DTO/parámetro/Bean Validation | 422, sin rejectedValue. |
| FK, UNIQUE u otra excepción de integridad no gestionada localmente | 409 CONFLICTO_INTEGRIDAD. |
| CHECK MySQL HY000/3819 clasificado como UncategorizedSQLException | 409 CONFLICTO_INTEGRIDAD, sin SQL ni valores. |
| Optimismo, deadlock o bloqueo como ConcurrencyFailureException | 409 CONFLICTO_CONCURRENCIA. |
| Regla común como sucursal inactiva entre autorización y apertura | Código/estado específico de BusinessRuleException. |
| Violación de valor de retorno, SQL inesperado o fallo de programación | 500 seguro, no se presenta como error de entrada. |

Se conservan 401/403 y los errores de dominio que ya manejan los controladores. No se convierten indiscriminadamente todas las excepciones SQL en 409: una columna inexistente sigue siendo un error interno. Todas las respuestas globales llevan no-store y evitan exponer SQL, valores rechazados, credenciales o contenido clínico.

## Migración V20

1. UNIQUE movimiento_stock(operacion_id,lote_id,tipo): una operación puede tocar varios lotes, pero no duplicar una entrada del mismo lote/tipo.
2. FK movimiento_stock(lote_id,sucursal_id)→existencia(lote_id,sucursal_id): el movimiento conserva su saldo de referencia en la misma sede.
3. UNIQUE caja(id,sucursal_id) y FK turno_caja(caja_id,sucursal_id)→caja: evita cruces de sede inconsistentes.
4. CHECK de destinatario textual U/O acorde con usuario_id/propietario_id en notificación y preferencia.
5. CHECK de tipo admitido en trabajos, reglas y preferencias de notificación.

No se modifica V1–V19, no hay borrados/cascadas ni compensaciones automáticas. Antes de aplicar sobre datos existentes, respaldar y ejecutar [auditoría de solo lectura](auditoria-previa-v20.sql). Un resultado anómalo debe revisarse; no se elimina una fila financiera para que la migración pase.

MySQL realiza commits implícitos de DDL: la serie completa de ALTER de Flyway no tiene rollback transaccional único. Si una restricción falla por datos anteriores, algunas anteriores pueden haberse creado. Desplegar en ventana controlada, revisar esquema/resultado y decidir recuperación con respaldo; no ejecutar clean ni repair automáticamente. Las pruebas usan bases aisladas nuevas y no equivalen a un ensayo sobre un respaldo de producción.

## Cada archivo nuevo

| Archivo | Propósito |
| --- | --- |
| backend/src/main/java/com/vetmanager/common/validation/DecimalRules.java | Límites/escala y guardas exactas de importes/cantidades para servicios. |
| .../Amount.java | Bean Validation compuesto para importe no negativo de dos decimales. |
| .../PositiveAmount.java | Importe positivo de dos decimales. |
| .../PositiveQuantity.java | Cantidad positiva de seis decimales. |
| .../NonNegativeQuantity.java | Decimal no negativo de seis decimales en los DTOs seleccionados. |
| .../BusinessRules.java | Predicados compartidos de versión y listas sin duplicados. |
| .../BusinessRuleException.java | Estado y código para reglas transversales, sin acoplarse a excepciones de otro módulo. |
| backend/src/main/java/com/vetmanager/branches/BranchGuard.java | Lock y validación de sede activa en la transacción de apertura. |
| backend/src/main/resources/db/migration/V20__business_integrity_guards.sql | Restricciones aditivas de movimientos, sedes y notificaciones. |
| backend/src/test/resources/contracts/decimals.json | Única fuente de 22 casos decimales compartida entre pruebas Java y TypeScript. No se incluye como dato de producción. |
| backend/src/test/java/com/vetmanager/common/validation/BusinessValidationTest.java | Verifica contrato en guardas y Bean Validation, nulos y versión obsoleta/negativa. |
| frontend/src/app/shared/validation/decimal-validator.ts | Patrones, validación exacta sin Number, directiva NG_VALIDATORS y cambio de modo. |
| frontend/src/app/shared/validation/decimal-validator.spec.ts | Verifica contrato compartido y ngForm inválido/válido al cambiar positividad. |
| docs/quality/matriz-reglas-negocio.md | Treinta reglas con responsabilidad por capa y evidencia de pruebas. |
| docs/quality/errores-y-correcciones.md | Hallazgos originales, defensas añadidas y correcciones de desarrollo, diferenciados. |
| docs/quality/auditoria-previa-v20.sql | Consultas SELECT previas, sin arreglos automáticos. |
| docs/quality/casos-de-prueba.md | Escenarios, resultados esperados y verificación final. |
| docs/quality/documentacion-tecnica.md | Este documento de decisiones, transacciones, errores, archivos y despliegue. |

Las rutas abreviadas ... de anotaciones y BusinessRules están en backend/src/main/java/com/vetmanager/common/validation/.

## Cada archivo modificado

| Archivo | Cambio y por qué |
| --- | --- |
| backend/.../common/web/GlobalExceptionHandler.java | Clasificación 409/422/500 y no-store; distingue retorno inválido y CHECK de MySQL sin revelar datos. |
| backend/.../sales/Money.java | Delega límites a DecimalRules y conserva redondeo y PosError. |
| backend/.../inventory/InventoryStock.java | Comparte límites y valida cantidad explícitamente al entrar a entry/out, además del DTO. |
| backend/.../sales/SaleDtos.java | Anotaciones compuestas para cantidades, importes y reintegros. |
| backend/.../cash/CashDtos.java | Anotaciones comunes para fondo, conteo y pagos; efectivo entregado sigue opcional en canales no efectivos. |
| backend/.../purchases/PurchaseDtos.java | Precisión común y distinción de cantidad positiva/costo no negativo. |
| backend/.../inventory/InventoryDtos.java | Validación compuesta de entradas/salidas y magnitudes no negativas. |
| backend/.../sales/SaleService.java | Versión y duplicados de devoluciones usan predicados comunes; transacción/estados preservados. |
| backend/.../cash/CashService.java | Versión/duplicados de métodos y BranchGuard antes de abrir. No modifica política de cierre/reembolso. |
| backend/.../purchases/PurchaseService.java | Versiones y líneas sin duplicados centralizadas, con error propio. |
| backend/.../inventory/InventoryService.java | Versiones de producto/proveedor centralizadas. |
| backend/.../surgery/SurgeryService.java | Comprobación compartida de versión conservando requisitos de reporte/estado. |
| backend/.../laboratory/LaboratoryService.java | Versión de solicitud centralizada; referencias/resultados conservan sus reglas específicas. |
| backend/.../medical/PrescriptionService.java | Versión de receta centralizada, sin alterar contenido emitido ni PDF histórico. |
| backend/.../billing/BillingService.java | Versión de comando centralizada; no se cambia contrato PAC ni criterio fiscal. |
| backend/.../branches/BranchService.java | Bloquea sucursal antes de comprobación/desactivación. |
| backend/.../notifications/NotificationRepository.java | Hora UTC de cola mediante método now() sobre MySQL. |
| backend/.../notifications/NotificationWorker.java | Usa ese reloj al producir/revalidar trabajos, manteniendo permisos y canales desactivados por defecto. |
| backend/src/test/.../common/web/GlobalExceptionHandlerTest.java | Casos de integridad, bloqueo, entrada/retorno y SQL conocido/desconocido. |
| backend/src/test/.../inventory/InventoryIT.java | Prueba entradas inválidas, copia SQL duplicada y rechazo de saldo negativo conservando el libro. |
| backend/src/test/.../sales/SalesIT.java | Doble cierre, carrera de sede y ajuste de fixture de reporte para mantener FK nueva. |
| backend/src/test/.../billing/BillingIT.java | No deja factura/operación al solicitar venta inexistente. |
| backend/src/test/.../security/AuthenticationIT.java | No deja mascotas/consultas huérfanas ante referencias inexistentes. |
| frontend/.../features/sales/sales.ts y sales.html | Patrones/directiva y errores de cantidades, pagos, descuentos y devoluciones. |
| frontend/.../features/cash/cash.ts y cash.html | Importe positivo en movimiento, cero válido para fondo/conteo y mensajes. |
| frontend/.../features/purchases/purchases.ts y purchases.html | Cantidades positivas y costos no negativos. |
| frontend/.../features/inventory/inventory.ts e inventory.html | Entrada/salida/envase positivos, mínimo/conteo no negativos. |
| frontend/.../features/billing/billing.ts | Reutiliza patrón decimal, sin cambiar reglas fiscales. |
| frontend/tsconfig.spec.json | Permite importar contrato JSON compartido únicamente en compilación de pruebas. |
| backend/README.md y frontend/README.md | Enlaces a esta revisión. |

## Decisiones a revisar

Medir latencias y bloqueos con volumen representativo; definir política operativa de reintento manual; ensayar V20 sobre una copia respaldada; revisar calendario cruzado de cirugías/otras actividades si se desea una agenda única de recursos; completar aceptación visual/accesibilidad formal y pruebas de recuperación. Estos puntos no se presentan como implementados por añadir validadores. No se inicia Fase 29.


## Resultado de la fase

94 pruebas backend y 56 frontend correctas en sus verificaciones finales, build Angular correcto con aviso de tamaño. Detalle de ejecuciones y alcance: [casos y resultados](casos-de-prueba.md). Los archivos de matriz, hallazgos y auditoría son parte de la entrega; V20 no se aplicó a datos reales. La siguiente fase requiere autorización independiente.
