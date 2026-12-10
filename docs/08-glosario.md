# Glosario

## Qué contiene

Reúne vocabulario clínico, operativo y técnico. Usar definiciones compartidas ayuda a redactar pantallas, historias de usuario y criterios de aceptación que distintas áreas puedan interpretar de la misma forma.

| Término | Significado |
| --- | --- |
| Propietario o responsable | Persona vinculada a la mascota. El responsable principal es el contacto operativo vigente. |
| Paciente o mascota | Animal que recibe atención. Se distingue mediante un identificador interno. |
| Cita | Reserva de tiempo en la agenda de un profesional. |
| Consulta | Episodio de atención clínica con hallazgos y plan. Puede originarse en una cita o en una visita espontánea. |
| Expediente clínico | Historial longitudinal del paciente que reúne sus eventos clínicos. |
| Enmienda | Corrección posterior con fecha, autor y motivo que preserva el registro original. |
| Diagnóstico presuntivo | Hipótesis clínica registrada mientras se completa la evaluación. |
| Aplicación | Administración de un producto al paciente. |
| Receta y dispensación | La receta contiene la indicación del veterinario. La dispensación registra lo entregado. |
| Lote | Identificador de un grupo de unidades del producto con trazabilidad compartida. |
| Movimiento y stock utilizable | Un movimiento documenta una entrada o salida. El stock utilizable suma unidades aptas y vigentes disponibles. |
| Venta, pago y reversa | La venta fija lo comercializado, el pago registra cómo se liquidó y la reversa compensa la operación con trazabilidad. |
| Turno y arqueo | El turno agrupa operaciones de caja. El arqueo compara efectivo esperado y efectivo contado. |
| Comprobante interno y documento fiscal | El comprobante registra el pago para la clínica. El documento fiscal sigue el régimen y proceso aplicables. |
| API REST | Interfaz HTTP para operar sobre recursos como mascotas y citas. |
| OpenAPI y Swagger | OpenAPI describe el contrato de la API. Swagger aporta herramientas para visualizarlo y explorarlo. |
| ORM, JPA y Flyway | El ORM vincula objetos y tablas. JPA define la API de persistencia usada por Spring Data JPA. Flyway aplica cambios versionados a la base de datos. |
| JWT y RBAC | JWT es un formato de token firmado en el diseño propuesto. RBAC asigna permisos mediante roles. |
| TLS y hash adaptativo | TLS protege la comunicación. Un hash adaptativo dificulta adivinar contraseñas a partir de sus valores almacenados. |
| Transacción, concurrencia e idempotencia | La transacción agrupa cambios indivisibles. La concurrencia ocurre cuando operaciones coinciden en el tiempo. La idempotencia evita efectos duplicados al repetir un intento. |
| Contenedor y Docker Compose | Un contenedor ejecuta un servicio con sus dependencias. Compose describe cómo iniciar y conectar los servicios de la aplicación. |
| Auditoría | Registro de acciones sensibles que permite reconstruir qué pasó, quién actuó y cuándo. |
| RPO, RTO y p95 | RPO mide la pérdida de datos tolerada en tiempo. RTO mide el plazo objetivo de recuperación. p95 resume la latencia para el 95 % de las solicitudes medidas. |
| MVP y criterio de aceptación | El MVP es la primera versión operable del alcance acordado. Un criterio de aceptación expresa un resultado verificable. |

## Ejemplo y decisiones para revisar

Ana reserva una cita para Luna. El veterinario registra la consulta y escribe una receta. Farmacia dispensa el producto y caja registra el pago. Si la clínica llama «consulta» tanto a la cita como al acto clínico, acordar etiquetas diferenciadas con el personal. Revisar también «propietario» frente a «responsable», «recibo» frente a «factura» y las unidades que usará el equipo.
