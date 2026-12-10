# Requerimientos funcionales

## Qué contiene

Describe qué debe poder hacer el personal y cómo comprobarlo. Un criterio de aceptación es un resultado observable que permite acordar cuándo se cumple un requisito. Los identificadores RF vinculan estos resultados con el mapa de módulos.

| ID | Fase | Requisito y criterio de aceptación |
| --- | --- | --- |
| RF-01 | MVP | Mostrar citas del día por estado y, según permisos, refuerzos pendientes y productos bajo mínimo. Los conteos coinciden con los registros filtrados en la zona horaria de la clínica. |
| RF-02 | MVP | Buscar, registrar y actualizar propietarios. Un teléfono compartido muestra coincidencias sin fusionar registros. |
| RF-03 | MVP | Registrar una mascota con identificador interno, nombre, especie, responsable y fecha de nacimiento exacta, estimada o desconocida. Buscar por nombre y propietario distingue a dos mascotas homónimas. |
| RF-04 | MVP | Crear, confirmar, marcar llegada, reprogramar, cancelar y marcar inasistencia en una agenda diaria por veterinario. Dos reservas concurrentes incompatibles dejan una sola cita vigente. |
| RF-05 | MVP | Consultar el expediente cronológico de una mascota con consultas, diagnósticos, vacunas, desparasitaciones y recetas. Cada entrada identifica fecha y autor. |
| RF-06 | MVP | Abrir una consulta con o sin cita, registrar motivo, hallazgos y plan, cerrar y añadir enmiendas. El cierre de una consulta vinculada marca la cita como atendida en la misma operación. |
| RF-07 | MVP | Asociar uno o varios diagnósticos presuntivos o confirmados a una consulta. Se puede cerrar indicando que la evaluación sigue en curso y sin inventar un diagnóstico. |
| RF-08 | MVP | Registrar vacuna aplicada con producto, lote, fecha, responsable y próximo refuerzo si corresponde. Una fecha de refuerzo genera una entrada en el filtro de pendientes al alcanzar su fecha. |
| RF-09 | MVP | Registrar desparasitación con producto, dosis, vía, fecha y responsable. La aplicación aparece en el historial preventivo y admite próxima fecha si corresponde. |
| RF-10 | MVP | Emitir receta interna con paciente, prescriptor e indicaciones por medicamento, y consultar sus versiones. La emisión deja una copia histórica consultable. |
| RF-11 | Futuro | Gestionar ingresos, ubicación, evolución, administración de tratamientos y alta de hospitalización. El alta conserva el historial de indicaciones y aplicaciones. |
| RF-12 | Futuro | Planificar cirugía, registrar consentimiento, procedimiento, anestesia y recuperación. Cada etapa queda asociada al episodio quirúrgico. |
| RF-13 | Futuro | Solicitar estudios, identificar muestras y validar resultados. Una corrección de resultado conserva la versión previa y su autor. |
| RF-14 | MVP | Dispensar desde una venta con acceso a las indicaciones pertinentes cuando se requiera receta. Una dispensación confirmada deja referencia a la venta y al lote cuando aplique. |
| RF-15 | MVP | Registrar entradas manuales, consumos, salidas por venta y ajustes con motivo. El saldo y los lotes disponibles se corresponden con sus movimientos. |
| RF-16 | Futuro | Gestionar proveedores, órdenes de compra y recepciones parciales. Cada recepción afecta el stock una sola vez. |
| RF-17 | MVP | Preparar ventas con líneas de producto o servicio, precio y cantidad. Confirmar conserva los importes de ese momento y genera las salidas asociadas. Una reversa autorizada referencia el original. |
| RF-18 | MVP | Abrir turno, cobrar íntegramente con un método, emitir comprobante interno y cerrar con arqueo. Un reintento de cobro devuelve el mismo resultado y una diferencia exige justificación. |
| RF-19 | Futuro condicionado | Emitir y cancelar documentos fiscales mediante el mecanismo aplicable una vez confirmadas jurisdicción e integración. La venta y el documento fiscal pueden consultarse por separado. |
| RF-20 | MVP | Consultar reportes operativos de citas por estado, cobros por turno y existencias por producto. Cada reporte aplica filtros de fecha y permisos y permite reconciliar su total con el detalle. |
| RF-21 | MVP | Gestionar cuentas, asignar roles predefinidos, desactivar accesos y auditar cambios. Un usuario desactivado pierde acceso según el criterio de seguridad acordado. |
| RF-22 | MVP | Configurar datos de clínica, zona horaria, moneda, horarios, catálogo de productos y servicios y mínimos de stock. Los cambios quedan auditados y preservan los importes históricos. |

## Procesos de punta a punta

1. **Recepción y agenda**. Buscar a Ana y Luna, crear solo los registros faltantes, elegir profesional y horario, confirmar y registrar llegada. Una visita espontánea entra directamente a consulta.
2. **Atención clínica**. El veterinario revisa antecedentes, documenta hallazgos y diagnóstico o evaluación pendiente, registra lo aplicado y emite indicaciones. Al cerrar, el expediente incorpora la consulta. Una corrección posterior queda como enmienda.
3. **Prevención y farmacia**. Una vacuna usada desde existencias genera consumo por lote. Si se vende un medicamento recetado, farmacia verifica la indicación y prepara la entrega. Recetar y aplicar se registran por separado para evitar descontar dos veces el mismo producto.
4. **Venta y caja**. Se agregan servicios y productos, se confirma la venta con su cobro, se entrega el comprobante interno y se compara el efectivo esperado con el contado al cierre.
5. **Operación futura**. Una cirugía puede requerir orden de laboratorio y hospitalización. Cada módulo conservará su propio seguimiento y aportará eventos al expediente.

## Justificación y revisión

Se especifica el resultado observable antes del diseño de pantallas. Por ejemplo, cancelar la cita de Luna libera el horario, pero conserva quién y cuándo la canceló. Revisar las excepciones de urgencias, cuándo se permite cobrar o entregar medicamentos, y qué documentos exige la operación desde el primer día.
