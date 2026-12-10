# Decisiones técnicas de Fase 3

El estado «propuesta» identifica el diseño recomendado para revisión. Las referencias DA remiten a los asuntos abiertos en [Fase 1](../03-requerimientos-no-funcionales.md).

| ID y vínculo | Propuesta | Ventaja | Costo o alternativa evaluada | Validación |
| --- | --- | --- | --- | --- |
| ADR-01 · DA-01 | Monolito modular con MySQL compartido y límites de escritura. | Atomicidad clínica y comercial, despliegue simple. | Comparte fallos y escalado. Microservicios exigirían coordinación distribuida. | Revisar grafo y probar dependencias sin ciclos. |
| ADR-02 | Angular standalone, rutas diferidas y estado por funcionalidad. | Menor carga inicial y propiedad clara del código. | Requiere convenciones para composición y estado; un almacén global añade coordinación y mantenimiento. | Medir carga y revisar recorridos transversales. |
| ADR-03 · DA-02 | JWT breve en memoria y sesión revocable consultada por petición. | Revocación efectiva y roles actualizados. | Añade consulta por petición y complejidad de renovación. Un JWT validado solo por firma mantiene acceso hasta caducar. | Probar revocación, latencia y carreras entre pestañas. |
| ADR-04 · DA-03 | Bloqueo por profesional y transacción de cobro con idempotencia persistida. | Protege agenda, stock y pago incluso con reintentos. | Esperas, interbloqueos y retención de intentos. La validación de disponibilidad en UI solo sirve para orientar. | Pruebas concurrentes sobre MySQL y pérdida de respuesta. |
| ADR-05 · DA-04 | UTC para instantes, fecha civil para negocio y decimal para importes. | Resultados reproducibles y precisión. | Conversión y formato explícitos en cada límite. | Confirmar redondeo, unidades, caducidades y horarios. |
| ADR-06 · DA-05 | Docker Compose para piloto, Flyway controlado y restauración ensayada. | Operación reproducible. | Host único y coordinación de migraciones. Alta disponibilidad exige otra topología. | Definir proveedor, alertas y simulacro con objetivos RNF. |
| ADR-07 · DA-06 | Auditar con datos mínimos y diferir adjuntos. | Rastro de cambios y menor exposición de contenido. | Mayor almacenamiento y necesidad de política de conservación. | Acordar retención, accesos y procedimiento de eliminación autorizado. |
| ADR-08 · DA-07 | REST versionada, OpenAPI y Problem Details. | Contrato verificable y manejo uniforme. | Mantener compatibilidad y ejemplos. | Validar esquema y simular errores por código. |
| ADR-09 · DA-08 | Mantener facturación fiscal condicionada y evaluar carga histórica por separado. | Permite validar datos y dependencias antes de habilitar el piloto. | Una obligación fiscal puede cambiar el plan. | Confirmar jurisdicción, dependencia fiscal y calidad de fuentes. |

Ejemplo de revisión de ADR-04: caja pierde la respuesta de V-024. Si la repetición devuelve el mismo pago y los lotes muestran una sola salida, el diseño pasa ese escenario. También probar que la misma clave con una solicitud distinta da 409 y que dos claves distintas no pagan la misma venta.

## Pendientes antes de Fase 4

- Confirmar compatibilidad exacta y soporte de Java, Spring Boot 3, Flyway, MySQL 8, Angular, Angular Material y Node. Acordar herramientas de CI y pruebas.
- Acordar expiración, retención de intentos de cobro y recuperación al recargar, política de sesión y manejo de operaciones en curso.
- Confirmar topología del piloto, responsables de operación, política de privacidad y conservación y dependencia fiscal.
- Revisar los seis documentos con los responsables del proyecto y registrar qué propuestas se aceptan o requieren prueba técnica. La siguiente fase requiere autorización explícita.


## Complemento Fase 26 · Sucursales autorizadas y análisis

Por elección expresa del usuario se amplía el modelo a varias sucursales en la organización. Se mantienen monolito modular, catálogos compartidos y MySQL transaccional. Existencias tienen clave lote/sucursal y las operaciones guardan sede. El contexto HTTP validado no sustituye los permisos clínicos ni crea organizaciones independientes. Los reportes usan SQL agregado y límites explícitos; exportación XLSX nativa y PDFBox existente evitan dependencias adicionales. Ventajas, costos, restricciones y decisiones pendientes: [sucursales y reportes](sucursales-y-reportes.md).
