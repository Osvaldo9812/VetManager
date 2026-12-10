# Modelo lógico y justificación de relaciones

Base de diseño: [requerimientos](../02-requerimientos-funcionales.md), [reglas](../06-reglas-de-negocio.md), [arquitectura backend](../architecture/backend.md) y [pantallas](../design/pantallas.md). El piloto usa una sola sede. La tabla clinica contiene configuración y su unicidad operativa se controla al inicializar. Agregar sedes requerirá revisar claves, permisos y saldos. El [ER](modelo-er.md) muestra cardinalidades físicas y el [diccionario](diccionario-datos.md) detalla columnas.

| Área | Relaciones y motivo |
| --- | --- |
| Identidad | Usuario y veterinario son 1:0..1. Una cuenta puede pertenecer a personal administrativo. Usuario–rol y rol–permiso son N:M mediante tablas puente con pares únicos. Usuario–sesión y sesión–token son 1:N para revocación por dispositivo y trazabilidad de rotación. |
| Propietarios y mascotas | Propietario–mascota es N:M a lo largo del tiempo mediante responsabilidad. Solo puede existir un vínculo abierto por mascota. Se guarda contacto una vez y el historial conserva fechas y responsables anteriores. Teléfono y nombre admiten coincidencias. |
| Especie y raza | Especie–raza y especie–mascota son 1:N. Una mascota admite raza opcional de su propia especie. |
| Agenda | Veterinario–cita, veterinario–horario y veterinario–bloqueo son 1:N. Mascota–cita es 1:N. Cita–evento es 1:N para distinguir la situación vigente de los cambios previos. |
| Atención | Mascota–expediente es 1:1 de negocio. Crear ambos en una transacción, con UNIQUE que protege el lado de expediente. Expediente–consulta y veterinario–consulta son 1:N. Cita–consulta es 1:0..1 y una consulta espontánea admite cita nula. Las FK compuestas fuerzan que cita y expediente correspondan al mismo paciente. |
| Contenido clínico | Consulta–medición, diagnóstico, enmienda, aplicación y receta son 1:N. Separarlos evita repetir el episodio por cada acto. Consulta–usuario es N:M mediante asignaciones. Aplicación tiene un veterinario y un producto y puede vincular lote del mismo producto. Una aplicación puede seguir a una previa, con máximo un seguimiento directo para cerrar el pendiente. Validar paciente, tipo y orden temporal. |
| Prescripción | Receta–versión–indicación son cadenas 1:N. Cada versión identifica prescriptor. La indicación conserva nombre e instrucciones tal como se emitieron y puede referenciar el catálogo. |
| Existencias | Producto–lote es 1:N. Lote–saldo es 1:0..1, con saldo para lotes operativos. Lote–movimiento es 1:N. Un producto sin lote comercial usa una sola identidad técnica SIN_LOTE por producto, con código reservado acordado. Un lote externo se conserva para trazabilidad clínica. |
| Venta y farmacia | Venta–línea es 1:N. La línea representa producto o servicio. Línea–lote es N:M mediante dispensación, que permite dividir cantidad entre lotes y asociar una indicación cuando proceda. La FK compuesta evita dispensar un producto distinto al vendido. Cada dispensación, aplicación con stock propio y devolución reincorporada origina un único movimiento por su FK única. |
| Caja | Cajero–turno y turno–pago son 1:N. Venta–pago y pago–comprobante son 1:0..1 físicamente y obligatorios al confirmar. Pago–reversa es 1:0..1 y la reversa referencia turno y autorizador. Reversa–devolución y dispensación–devolución son 1:N físicos, con validación del pago original y de cantidad en aplicación. La solicitud idempotente referencia el pago resultante. |
| Compras futuras | Proveedor–orden, orden–línea, orden–recepción y recepción–detalle son 1:N. Recepción y línea de orden se relacionan por detalle con lote y cantidad. Permite recepciones parciales sin copiar catálogo. |
| Fiscalidad futura | Venta–factura es 1:N preliminar para registrar intentos documentales y sustituciones; factura–evento es 1:N. Confirmar cardinalidad fiscal y cancelación según jurisdicción. El receptor histórico es una instantánea. |
| Auditoría | Usuario–evento es 1:N opcional para acciones de sistema. El objetivo tipado es una referencia documental sin FK polimórfica; cada vínculo de negocio que sostiene integridad tiene su propia FK. |

Dashboard y reportes son lecturas de las fuentes operativas, agrupadas por permisos y fecha local. Expediente es el ancla de identidad y se arma con eventos clínicos existentes. El saldo por lote es una proyección mantenida en la transacción de escritura. Los precios de venta, instrucciones emitidas y datos fiscales son instantáneas deliberadas para preservar evidencia histórica.

## Extensiones clínicas futuras

- **Hospitalización**. Expediente 1:N estancia, ubicación 1:N estancia, estancia 1:N evolución, indicación y administración. La administración referencia la indicación para separar lo pautado de lo aplicado.
- **Cirugías**. Expediente 1:N procedimiento, procedimiento 1:N consentimiento, registro anestésico y observación de recuperación. Cada registro se atribuye a personal autorizado.
- **Laboratorio**. Expediente 1:N orden, orden 1:N muestra, muestra 1:N resultado y resultado 1:N versión. Una corrección agrega versión con autor.

Estos tres módulos se identifican a nivel conceptual. Campos y restricciones físicos quedan para el diseño de cada flujo futuro. Compras y facturación sí tienen tablas exploratorias en el borrador.
