# Reglas de negocio

## Qué contiene

Define condiciones que VetManager debe preservar. Una transacción aplica todos los cambios de una operación juntos o revierte el conjunto. La idempotencia garantiza que repetir un mismo intento produce un solo efecto registrado.

| ID | Regla propuesta |
| --- | --- |
| RN-01 | Identificar cada mascota con ID interno y vincularla a un responsable principal activo. Al cambiar de responsable se conserva el historial. Un teléfono repetido es una coincidencia para revisar. |
| RN-02 | La cita requiere inicio anterior al fin y disponibilidad del veterinario. Citas programadas, confirmadas y con llegada ocupan horario. Una cita que termina a las 10:30 permite otra a partir de las 10:30. Reprogramar valida el destino antes de liberar el horario anterior. |
| RN-03 | Una cita programada puede confirmarse o pasar a llegada. Programada o confirmada puede cancelarse o marcarse como inasistencia una vez iniciada la franja para este último caso. Tras llegada, puede finalizar como atendida al cerrar la consulta o cancelarse con motivo si la atención todavía no comenzó. Estados terminales conservan historial. Una cita puede tener una sola consulta y la atención espontánea puede carecer de cita. |
| RN-04 | El cierre exige veterinario, paciente, motivo, evaluación y plan. Registrar diagnósticos presuntivos, confirmados o evaluación pendiente. Tras el cierre, conservar el texto original y añadir correcciones con autor, fecha y motivo. |
| RN-05 | Toda aplicación tiene paciente, producto, fecha y responsable. Las vacunas requieren lote. Diferenciar aplicación histórica o externa de aplicación con stock propio. Solo esta última genera un movimiento, en la misma transacción que la aplicación. No permitir salidas de lotes vencidos. |
| RN-06 | La receta emitida registra prescriptor, medicamento, dosis con unidad, vía, frecuencia y duración o instrucción equivalente. La corrección genera una versión vinculada. Emitir una receta por sí solo carece de efecto en existencias. |
| RN-07 | Cada salida de inventario registra origen, cantidad y lote si corresponde. Nunca deja saldo negativo. Las correcciones se hacen con movimiento compensatorio y motivo. Al revertir una venta, devolver al stock solo unidades efectivamente recibidas y aptas para reincorporación. |
| RN-08 | Confirmar venta, pago y movimientos de salida en una sola transacción para el flujo MVP. Si no hay stock o el turno está cerrado, la venta sigue pendiente y no se registra pago. Un intento repetido con la misma clave y datos recupera el resultado. Reutilizar la clave con datos distintos produce conflicto. |
| RN-09 | Cada cajero tiene como máximo un turno abierto. El efectivo esperado suma fondo inicial y cobros en efectivo y resta reembolsos en efectivo. Los otros medios se concilian por separado. Cerrar registra contado y motivo si existe diferencia. |
| RN-10 | Revertir una venta confirmada exige autorización, motivo, turno abierto y referencia original. La operación conserva el original, registra el reembolso y la devolución física que corresponda. Una venta admite una reversa total en el MVP. |
| RN-11 | Un comprobante interno acredita el pago registrado en VetManager. La facturación fiscal se trata como proceso separado sujeto a la jurisdicción aplicable. |
| RN-12 | Las métricas usan la zona horaria de la clínica y el alcance del usuario. Un refuerzo pendiente es el que alcanzó su fecha y sigue sin aplicación de seguimiento registrada. El stock bajo mínimo compara saldo utilizable con el umbral configurado. |

## Ejemplo y justificación

Dos recepcionistas intentan reservar a la misma veterinaria de 10:00 a 10:30. Solo una reserva debe confirmarse. Comprobar disponibilidad al mostrar la agenda ayuda a elegir, pero la condición también debe validarse al guardar para cubrir cambios simultáneos. Si el cobro de Luna se confirma y se pierde la respuesta, caja debe poder reintentar y recuperar el mismo comprobante.

## Decisiones para revisar

Confirmar duración mínima de citas, tolerancia de inasistencia, cuándo se considera iniciada la atención, datos mínimos de receta y uso de lotes, elegibilidad de devoluciones, medios de pago y quién puede justificar diferencias. Validar qué ocurre si un cobro externo se confirma antes de que VetManager pueda registrar la venta.
