# Alcance del MVP y cierre de Fase 1

## Qué contiene

Establece la primera entrega operativa, las capacidades futuras y los criterios de revisión. MVP significa producto mínimo viable. Aquí es la versión con la que una sede puede completar y auditar la atención habitual.

## Incluido en el MVP propuesto

- Dashboard operativo por rol, propietarios, mascotas y agenda diaria.
- Expediente cronológico, consultas con o sin cita, diagnósticos, vacunas, desparasitación y recetas internas.
- Farmacia con dispensación básica, inventario con lotes según producto y entradas manuales, venta y caja con pago íntegro, recibo interno y reversa total autorizada.
- Reportes operativos, usuarios y roles, auditoría de acciones sensibles y configuración básica.
- Seguridad, respaldo, restauración y consistencia descritos en los requerimientos no funcionales.

## Futuro o condicionado

Hospitalización, cirugías y laboratorio estructurados. Compras y proveedores, facturación fiscal, cuentas por cobrar, pagos parciales o mixtos, múltiples sedes, portal de propietarios, recordatorios externos, adjuntos, integraciones, analítica avanzada, seguros e IA. Si el piloto depende de un documento fiscal, decidir si se integra un proceso externo autorizado o se amplía el alcance antes de operar.

## Escenarios para aceptar el MVP

| Escenario | Resultado esperado |
| --- | --- |
| Ana agenda a Luna y se presenta | Recepción encuentra el registro correcto, evita solapamientos y marca llegada. El cierre de consulta finaliza la cita y actualiza el expediente. |
| Luna llega espontáneamente para atención | El veterinario registra y cierra la consulta sin inventar una cita. Una corrección conserva la versión original. |
| Luna recibe una vacuna de la clínica y un medicamento para llevar | La aplicación y la dispensación generan movimientos separados por origen. El recibo y el arqueo coinciden con el pago. |
| Dos usuarios intentan vender la última unidad y uno reintenta el cobro | Una venta consume la unidad. El reintento recupera el mismo comprobante y el stock permanece consistente. |
| Se desactiva una cuenta y se simula pérdida de datos | Se verifica la revocación conforme a la política acordada y se mide la recuperación desde respaldo. |

## Criterios para considerar completada la Fase 1

- Revisar los ocho documentos y validar los escenarios con representantes de recepción, clínica, inventario y caja.
- Aceptar el alcance y las exclusiones, los responsables por proceso, la matriz de permisos y las reglas para casos normales y excepciones.
- Acordar las metas no funcionales del piloto y confirmar jurisdicción, dependencias fiscales, receta, datos iniciales y conservación. Asignar responsable y fecha de decisión a los asuntos que puedan diferirse.
- Aprobar las hipótesis que condicionan el diseño y registrar decisiones arquitectónicas abiertas con su criterio de resolución.
- Obtener aprobación explícita del usuario para comenzar la Fase 2. Esta revisión documental queda pendiente de validación.

## Ejemplo y decisión para revisar

Una clínica puede vender y conciliar las dosis que ingresó manualmente durante el piloto. El flujo formal de órdenes de compra agrega valor cuando el volumen y la recepción parcial lo justifican. Confirmar si la clínica piloto puede operar de esa manera y si los controles fiscales o clínicos obligan a cambiar el alcance.
