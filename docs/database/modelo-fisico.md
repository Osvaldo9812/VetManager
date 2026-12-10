# Modelo físico MySQL 8

Usar MySQL 8.0.16 o posterior dentro de MySQL 8, InnoDB, utf8mb4 y colación utf8mb4_0900_ai_ci. Verificar la versión exacta en Fase 5. Desde 8.0.16, MySQL aplica CHECK. Una condición con NULL puede evaluarse como desconocida, por lo que los casos obligatorios se protegen con NOT NULL o comprobaciones explícitas. [Manual MySQL de CHECK](https://dev.mysql.com/doc/refman/8.0/en/create-table-check-constraints.html)

El [SQL preliminar](esquema-preliminar.sql) es un DDL para un esquema vacío de revisión. El [diccionario](diccionario-datos.md) lista tipos, PK, FK, nulabilidad, claves e índices. Las FK usan la acción restrictiva por defecto de InnoDB. Las columnas generadas de responsabilidad y turno materializan una clave única solo mientras el registro está abierto; los cerrados producen NULL. [Manual MySQL de claves foráneas](https://dev.mysql.com/doc/refman/8.0/en/create-table-foreign-keys.html)

## Índices y consistencia

- **Búsquedas**. Nombre, teléfono, SKU y código favorecen igualdad y prefijos. Validar normalización de teléfono y búsqueda por palabras antes de incorporar índices de texto. No imponer unicidad a datos de contacto.
- **Agenda y clínica**. Índice por profesional, estado e inicio para encontrar solapamientos y uno por inicio para resúmenes diarios. Expediente y eventos usan FK y fecha para la cronología. Filtrar fechas UTC por límites del día local calculados fuera de SQL.
- **Caja y stock**. Turno y fecha para arqueos, lote y fecha para kardex, folios únicos para comprobantes. Claves únicas en origen de stock e idempotencia para que una repetición no duplique el efecto. Verificar planes con EXPLAIN y datos sintéticos. Cada índice adicional aumenta el costo de escritura.
- **Tipos**. BIGINT UNSIGNED para identidades, DATETIME(6) en UTC para instantes y DATE para caducidad o fecha civil. Configurar zona UTC en todas las conexiones. Usar DECIMAL y acordar precisión de unidad, redondeo y escala por moneda.

## Reglas a implementar como transacciones

1. **Alta de mascota y cambio de responsable.** Crear mascota, expediente y vínculo inicial juntos. Bloquear mascota para cambiar responsable, cerrar vínculo anterior y abrir el nuevo. Validar que no queden huecos indebidos ni se use un propietario archivado.
2. **Cita y consulta.** Bloquear la fila de veterinario antes de evaluar horarios, bloqueos y solapamiento. En reprogramaciones con cambio de profesional, adquirir bloqueos en orden estable. Validar transiciones y guardar evento. Cierre de consulta y cita atendida se confirman juntos. Verificar coherencia del veterinario de la consulta con la asignación vigente.
3. **Aplicación y venta.** Comprobar origen, vigencia, tipo de lote y unidades. Bloquear saldo, agregar movimiento y actualizar proyección juntos. Validar que el lote y cantidad del movimiento coincidan con su origen. La línea de servicio carece de salida de stock.
4. **Pago y reversa.** Bloquear venta, turno y lotes en orden acordado. Confirmar total calculado, moneda, turno abierto, pago único, movimientos, comprobante e idempotencia juntos. La reversa verifica autorización, pago original, devolución y aptitud. El arqueo suma cobros y resta reembolsos por método. Las escrituras de negocio sensibles se auditan en la misma transacción.
5. **Compras futuras.** Validar que detalle de orden y recepción pertenezcan a la misma orden, que lote coincida con producto y que las cantidades acumuladas respeten lo pedido. Al diseñar la recepción definitiva, añadir origen tipado de compra en movimiento_stock con FK única a recepcion_compra_linea y validar que el lote coincida. El borrador llega hasta el detalle de recepción y conserva el movimiento manual del MVP.
6. **Historial.** Cierre vuelve inmutable el contenido original en aplicación. Enmiendas, versiones emitidas, movimientos, pagos y eventos se agregan con actor y fecha. El borrador usa restricciones relacionales y requiere permisos de escritura adecuados para sostener esa política.

## Baja lógica y retención

Usar archivado_en en propietarios, mascotas, productos, servicios y proveedores. Las búsquedas operativas ocultan archivados y los históricos conservan sus referencias. Impedir archivar responsables con vínculos activos sin resolver y gestionar citas o stock pendiente antes de archivar. Usuario usa desactivado_en y revocación de sesiones. Catálogos y profesionales con activo cambian disponibilidad manteniendo historial.

Cancelar citas, enmendar consultas, compensar stock y revertir pagos mediante sus mecanismos propios. Las FK restrictivas protegen registros vinculados. Supresión o anonimización excepcional requiere política de conservación, análisis de referencias y auditoría. La retención de tokens e idempotencia debe conciliarse con recuperación y trazabilidad.

## Validación pendiente

Probar el DDL en MySQL limpio antes de convertirlo en migraciones. Cubrir 1:1 y N:M, referencias cruzadas, simultaneidad, cierres, caducidad, conciliación y restauración. Confirmar formatos de registro profesional, política de lotes y devoluciones, jurisdicción fiscal, escala monetaria y conservación clínica.
