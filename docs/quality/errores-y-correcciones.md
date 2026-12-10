# Fase 28 · Registro de hallazgos y correcciones

No se observaron datos reales ni se ejecutó una reparación sobre una base operativa. «Defensa adicional» indica una limitación de la garantía en base de datos, no evidencia de que ya hubiera corrupción. Los contratos y comportamientos aprobados se conservan.

| ID | Hallazgo | Clase / impacto | Corrección y evidencia |
| --- | --- | --- | --- |
| E28-01 | Patrones de cantidad permitían cero en compras, entradas/salidas y ventas aunque Bean Validation lo rechazaba. | Inconsistencia UI/API: se podía enviar un formulario aparentemente válido y recibir 422. | Directive Angular DecimalValidator, NG_VALIDATORS y mensajes Material. Cero sigue permitido en importes, mínimos, conteos y reintegros cuando corresponde. Contrato JSON común y pruebas ngForm. |
| E28-02 | Precisión y rangos repetidos en Money, InventoryStock y DTOs económicos. | Mantenibilidad: riesgo de cambiar una regla en una capa y no otra. | DecimalRules, cuatro anotaciones compuestas y patrones Angular compartidos. Servicio/Bean/Angular verifican los mismos 22 límites canónicos. |
| E28-03 | Versiones y comprobación de filas duplicadas repetidas. | Mantenibilidad y riesgo de deriva. | BusinessRules.version/distinct usados en caja, ventas, compras, inventario, laboratorio, cirugía, receta y fiscalidad según el caso. Se conservan excepciones/mensajes de módulo. |
| E28-04 | Excepciones de integridad o concurrencia que escapaban de manejadores locales terminaban en 500 genérico. | Respuesta inadecuada a conflictos de datos/bloqueo/optimismo. | Manejador global devuelve 409 con código específico y sin SQL ni datos rechazados. No realiza reintentos automáticos de operaciones financieras. |
| E28-05 | ConstraintViolationException de entrada se trataba siempre como fallo interno. | Entrada inválida podía producir 500. | 422 para entrada; una violación de valor de retorno permanece 500. Prueba explícita de ambos caminos. |
| E28-06 | Connector/J devuelve el CHECK de cantidad negativa como HY000/3819 y Spring lo clasifica UncategorizedSQLException. | Hallazgo confirmado al ejecutar la prueba de MySQL: un CHECK podía seguir produciendo 500 aun con manejador de DataIntegrityViolationException. | Se reconoce específicamente 3819 como conflicto de integridad. Un SQL incorrecto, por ejemplo columna inexistente 1054, sigue siendo 500. Pruebas de clasificación sin exponer SQL. |
| E28-07 | Desactivación de sucursal comprobaba turnos antes de adquirir una exclusión mutua compartida con apertura. | Carrera posible: un filtro de acceso válido no protege una escritura posterior contra desactivación concurrente. | BranchGuard bloquea la sucursal y exige activa al abrir. BranchService bloquea esa fila antes de comprobar turnos/desactivar. Prueba con dos transacciones y latches, sin sleeps para decidir el resultado. |
| E28-08 | Idempotencia de inventario estaba en servicio, sin UNIQUE de movimiento por operación/lote/tipo. | Defensa adicional ante un escritor defectuoso o SQL directo. | UNIQUE en V20; una copia directa del movimiento se rechaza y saldo/historial permanecen iguales. |
| E28-09 | Turno y caja tenían FKs separadas a sucursal, sin garantizar que fueran la misma. | Defensa adicional contra atribución inconsistente entre sedes. | FK compuesta turno(caja_id,sucursal_id)→caja. Se adaptó un fixture antiguo de reportes para crear una caja en la sede correcta en vez de introducir deliberadamente la inconsistencia. |
| E28-10 | Movimiento tenía lote/sucursal válidos por separado, pero el saldo de ese par podía borrarse sin FK desde el movimiento. | Defensa adicional para conservar la relación del libro de movimientos con su saldo. | FK movimiento(lote_id,sucursal_id)→existencia. No se habilitan borrados físicos ni cascadas. |
| E28-11 | Destinatario textual de notificación podía no coincidir con su usuario/propietario FK si se escribía fuera de la API. | Defensa adicional de integridad de la cola. | CHECK de identidad U/O y de tipos admitidos en V20. Se mantiene exactamente un destinatario, como en V19. |

| E28-12 | El productor de avisos usaba hora JVM y la cola decidía disponibilidad con hora MySQL; algunos casos inmediatos quedaban QUEUED. | Sensibilidad a desfase temporal entre dos relojes, observada en la regresión. | NotificationRepository.now() centraliza UTC de MySQL para generar y revalidar la cola; no se añaden sleeps para ocultar el problema. |

## Hallazgos que no requieren cambiar una regla aprobada

- Agenda ya bloquea veterinario y consulta conflictos entre sedes; no se sustituyó por un UNIQUE que solo detectaría inicios idénticos y perdería intervalos parcialmente superpuestos.
- Jaulas y turno abierto ya tienen unicidad mediante columnas generadas. Se conservan esos mecanismos y sus pruebas concurrentes.
- Precio cero, fondo inicial cero, descuento cero y reintegro cero son válidos en los flujos actuales. No se prohibieron al introducir cantidades positivas.
- Cantidad de medicamento y peso clínico tienen semánticas/escalas diferentes. No se aplicó el validador económico genérico a dosis o signos vitales.
- El correo usa aceptación SMTP, no entrega final; el canal real sigue desactivado por defecto y WhatsApp continúa sin transporte. No se activó ningún canal.
- Repetir el cierre con la misma clave y datos es una recuperación idempotente, no cerrar dos veces. Con una clave nueva se rechaza.
- No se cambiaron catálogos SAT ni criterios fiscales. Se prueba integridad transaccional y existencia de venta, no se declara homologación fiscal productiva.

## Incidencias de implementación/pruebas

Se corrigió un problema de sustitución mecánica de anotaciones durante compilación (faltaba separar anotación y tipo), y el test Angular de cambio de modo se adaptó a señales para probar correctamente el ciclo de detección de cambios. La prueba de CHECK se ajustó al tipo real de excepción observado en Connector/J. Estos son problemas de desarrollo de esta fase, no defectos imputados a datos de la clínica. Los resultados finales se registran por separado.
