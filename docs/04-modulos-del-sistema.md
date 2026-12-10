# Módulos y entidades principales

## Qué contiene

Delimita responsabilidades y dependencias. Una entidad representa algo que conserva su identidad en el tiempo, como una cita que se reprograma. Las relaciones siguientes son conceptuales y se detallarán en el diseño posterior.

| Módulo | Fase | Responsabilidad y entidades |
| --- | --- | --- |
| Dashboard | MVP | RF-01. Resume agenda, prevención y stock. Calcula indicadores sobre registros de origen y según rol. |
| Propietarios | MVP | RF-02. Propietario, datos de contacto y vínculo de responsabilidad con mascota. |
| Mascotas | MVP | RF-03. Mascota, especie, raza opcional y estado. Depende del responsable registrado. |
| Agenda | MVP | RF-04. Cita, horario del profesional y bloqueo de disponibilidad. |
| Expedientes clínicos | MVP | RF-05. Expediente lógico por mascota e historial construido con eventos clínicos. |
| Consultas | MVP | RF-06. Consulta, mediciones, plan y enmiendas. La cita es opcional. |
| Diagnósticos | MVP | RF-07. Diagnóstico asociado a la consulta, con certeza y observaciones. |
| Vacunas | MVP | RF-08. Aplicación, producto, lote y próxima fecha cuando aplique. |
| Desparasitación | MVP | RF-09. Aplicación preventiva, producto, dosis y próxima fecha cuando aplique. |
| Recetas | MVP | RF-10. Receta y líneas de indicaciones asociadas a una consulta. |
| Hospitalización | Futuro | RF-11. Estancia, ubicación, evolución y administración de tratamientos. |
| Cirugías | Futuro | RF-12. Procedimiento, consentimiento, registro anestésico y recuperación. |
| Laboratorio | Futuro | RF-13. Orden, muestra y resultado. Depende de mascota y episodio clínico. |
| Farmacia | MVP | RF-14. Dispensación vinculada a venta y receta cuando corresponda. |
| Inventario | MVP | RF-15. Producto, lote, movimiento y saldo. Recibe movimientos clínicos y comerciales. |
| Compras | Futuro | RF-16. Proveedor, orden, recepción y detalle recibido. |
| Ventas | MVP | RF-17. Venta, detalle y reversa. Conserva precios históricos. |
| Caja | MVP | RF-18. Turno, pago, comprobante interno y arqueo. |
| Facturación | Futuro condicionado | RF-19. Documento fiscal, referencia de venta y estado de emisión o cancelación. |
| Reportes | MVP | RF-20. Consultas consolidadas de agenda, caja e inventario. |
| Usuarios y permisos | MVP | RF-21. Usuario, rol, permiso y evento de auditoría. |
| Configuración | MVP | RF-22. Clínica, parámetros, servicios y reglas operativas del catálogo. |

## Relaciones y justificación

- Un propietario puede ser responsable de varias mascotas. Cada mascota tiene un responsable principal activo y puede conservar vínculos anteriores.
- Una mascota tiene un expediente lógico con muchas consultas. Una cita tiene como máximo una consulta vinculada. Una consulta puede tener varios diagnósticos, aplicaciones y recetas.
- Un producto puede tener varios lotes. Cada movimiento identifica su origen y el lote cuando se controla por lote. Una venta tiene uno o más detalles y un único pago íntegro en el MVP. Un turno reúne muchos pagos.
- Separar consulta, aplicación y dispensación permite distinguir lo que se observó, lo que se administró y lo que se entregó. Si el veterinario aplica una vacuna a Luna, el expediente muestra la aplicación y el inventario registra una salida. Caja puede cobrar el servicio de vacunación en una línea de servicio sin generar otra salida del mismo producto.

## Decisiones para revisar

Confirmar quién mantiene los catálogos, qué productos requieren lote o receta, qué campos de medición se requieren y qué relaciones históricas puede ver cada perfil. Validar si hay casos frecuentes de copropiedad o responsabilidad temporal.
