# Arquitectura backend Spring Boot

Organizar por capacidad de negocio y separar dentro de cada paquete API HTTP, casos de uso, dominio y persistencia. Los controladores transforman DTOs, los casos de uso coordinan seguridad y transacciones, el dominio expresa reglas y los adaptadores persisten con Spring Data JPA. Un DTO es el objeto de entrada o salida del contrato. Mantenerlo separado de las entidades evita que cambios internos o campos sensibles se filtren a HTTP; el costo es el mapeo explícito.

~~~mermaid
flowchart LR
  H["Controller y DTO"] --> A["Caso de uso"]
  A --> D["Modelo y reglas"]
  A --> P["Puerto de persistencia"]
  J["Adaptador Spring Data JPA"] -. implementa .-> P
  J --> M[("MySQL 8")]
~~~

## Límites de módulos

| Paquete | Responsabilidad |
| --- | --- |
| identidad | Usuarios, roles, autenticación y sesiones. |
| propietarios y mascotas | Contacto, identidad del paciente y vínculo de responsabilidad. |
| agenda | Disponibilidad, citas y transiciones. |
| clinica | Expediente, consultas, diagnósticos, vacunas, desparasitación y recetas, separados internamente por capacidad. |
| inventario | Productos, lotes, movimientos y saldos. |
| ventas | Líneas, dispensación, confirmación y reversa. |
| caja | Turnos, pagos, comprobantes y arqueo. |
| configuracion | Clínica, horarios, moneda y catálogo de servicios. Inventario conserva la propiedad de productos y mínimos. |
| dashboard y reportes | Proyecciones de lectura, filtros y totales autorizados. |
| auditoria | Escritura y consulta controlada de eventos. |

Cada módulo publica contratos estrechos de aplicación para otros módulos. Prohibir importar repositorios internos ajenos y verificar dependencias sin ciclos mediante pruebas de arquitectura. Ventas orquesta Caja e Inventario; Caja conserva la titularidad de pagos y turnos. Clínica consulta o cambia Agenda a través de su contrato y registra aplicaciones con Inventario cuando corresponde. Hospitalización, cirugías, laboratorio, compras y facturación quedan como extensiones posteriores.

Aplicar responsabilidad única al separar adaptadores de decisiones de negocio. Aplicar inversión de dependencias cuando el caso de uso depende de un contrato de persistencia o reloj; segregar interfaces por consumidor. Sustituir adaptadores en pruebas preservando su contrato. Agregar métodos o adaptadores para extender una integración cuando exista variación real. Esta lectura de SOLID evita crear una interfaz por cada clase.

## Escrituras, bloqueos y reintentos

- **Agenda.** Bloquear una fila estable por profesional, leer con bloqueo las citas vigentes y aplicar inicio existente < nuevo fin y fin existente > nuevo inicio. Todo cambio que altere disponibilidad usa el mismo protocolo, incluidos horarios y reprogramaciones. Si cambia el profesional, adquirir ambos bloqueos en orden estable. Conservar origen hasta validar destino. Esto evita carreras incluso en agendas vacías y serializa escrituras del mismo profesional. [MySQL, lecturas con bloqueo](https://dev.mysql.com/doc/refman/8.0/en/innodb-locking-reads.html)
- **Clínica.** Cerrar consulta y actualizar cita en una transacción. Proteger el cierre concurrente y la unicidad de consulta por cita con restricciones. Persistir las enmiendas como registros vinculados. La aplicación de stock propio y su consumo se confirman juntos.
- **Caja e inventario.** Establecer orden común de bloqueos para venta, turno y lotes, y comprobar estados tras adquirirlos. Usar restricción o guardia estable por cajero al abrir turno. Cerrar turno bajo el mismo bloqueo que usa el cobro. Releer stock utilizable antes de descontar. En fallo, revertir la operación completa y reintentar transacciones abortadas por interbloqueo con límite y la misma clave.
- **Idempotencia.** Clave única en el ámbito de actor y operación con huella del recurso y solicitud. Reservar clave, registrar resultado y efectuar pago y salidas en la misma transacción. Dos intentos concurrentes convergen en el resultado persistido tras confirmar; si la transacción aborta, puede repetirse. Una clave con huella distinta produce 409. La venta también impide un segundo pago con otra clave. Definir ventana de retención y recuperación tras recargar antes de implementar. Un proveedor externo de pagos necesitaría conciliación propia y queda pendiente de diseño.

Aplicar validación de DTO en el límite, invariantes al ejecutar el caso de uso y restricciones únicas, claves foráneas y checks en base de datos. Usar proyecciones paginadas para listados y revisar consultas para evitar lecturas repetitivas por fila. Desactivar acceso perezoso desde la capa web y delimitar transacciones en aplicación.

## Eventos, auditoría y telemetría

Distinguir evento de negocio, auditoría y log técnico. Una reversa produce un hecho de negocio; su auditoría conserva actor, instante UTC, acción, entidad, resultado y traceId. Para cambios confirmados, guardar auditoría en la misma transacción. Para rechazos de seguridad, registrar aparte para que el rollback de negocio preserve la evidencia del intento. Aplicar acceso restringido y escritura por adición desde la aplicación. Minimizar cambios registrados y restringir su consulta. La consistencia de auditoría acopla su disponibilidad a operaciones críticas y aumenta almacenamiento.

Emitir logs estructurados con servicio, nivel, código, duración y traceId. Excluir contraseñas, tokens, payloads clínicos y datos de pago. Medir errores, latencia, salud, respaldos y conflictos. Los efectos externos futuros que deban entregarse con garantías pueden usar una bandeja transaccional o outbox, con consumidores idempotentes; añade infraestructura y se reserva para una integración real.
