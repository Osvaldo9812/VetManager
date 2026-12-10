# Complemento autorizado · Varias sucursales y reportes

La Fase 26 amplía el piloto de una sede por elección expresa del usuario: **Ampliar a varias sucursales**. Se conserva el monolito modular y la base MySQL compartida. No es una arquitectura de clínicas independientes ni un SaaS multitenant.

```mermaid
erDiagram
 sucursal ||--o{ usuario_sucursal : permite
 usuario ||--o{ usuario_sucursal : accede
 sucursal ||--o{ mascota : registra
 sucursal ||--o{ cita : programa
 sucursal ||--o{ consulta : atiende
 sucursal ||--o{ aplicacion : aplica
 sucursal ||--o{ existencia : almacena
 lote ||--o{ existencia : tiene
 sucursal ||--o{ movimiento_stock : registra
 sucursal ||--o{ orden_compra : compra
 sucursal ||--o{ venta : vende
 sucursal ||--o{ caja : dispone
 caja ||--o{ turno_caja : abre
 sucursal ||--o{ gasto_administrativo : registra
 venta ||--o{ comprobante_fiscal : origina
```

## Límites y decisiones

- Propietarios, pacientes, profesionales, productos, lotes, proveedores, catálogos y emisor fiscal comparten identidad en la organización. El campo de la mascota indica **sucursal de alta**, no exclusividad clínica: puede recibir consultas en distintas sedes. El historial conserva los permisos clínicos previos. El acceso clínico no se sustituye por permisos de reportes.
- Citas, consultas, aplicaciones, ventas, cajas, turnos, compras y movimientos conservan sucursal de origen. No hay operación para mover silenciosamente estas transacciones a otra sede.
- Existencia tiene PK `(lote_id,sucursal_id)`. El mismo lote del fabricante puede existir en dos sedes con cantidades distintas. Una venta de la sede norte no utiliza existencias de la sede sur. Se conserva el bloqueo global de producto, seguro aunque reduzca concurrencia entre sedes; optimizarlo requiere medir y definir orden de bloqueos.
- Una persona no puede atender dos citas simultáneas aunque estén en distintas sedes. Disponibilidad base de profesionales y catálogos se comparten; los tiempos de traslado y agendas específicas por sede requieren definición posterior.
- Antes de V18 los datos pertenecían a una sola clínica. DEFAULT 1 y las FKs los atribuyen a **Clínica original** y conservan cantidades e historial. No se inventa su distribución histórica en nuevas sucursales.
- El filtro valida `X-Branch-Id` después del JWT: exige sede activa para operar y admite sedes inactivas autorizadas en lecturas de reportes. ReportService vuelve a comprobar las sucursales solicitadas. ThreadLocal se limpia con finally para no reutilizar contexto en otra petición del pool.
- Usuarios sin asignaciones conservan acceso a Clínica original por compatibilidad. Al crear su primera asignación se materializa ese acceso; una fila permitido=false permite revocarlo. BRANCH_ALL concede todas las sedes (solo activas para operar) y no se limita por esa asignación explícita. La UI lo explica.
- No se elimina físicamente una sede. Desactivarla impide operar en ella, pero mantiene disponible su historial en reportes para usuarios autorizados. El selector de reportes identifica las sedes inactivas. No se permite desactivarla con turnos abiertos.
- Los trabajos fiscales globales conservan la sede de la venta durante el procesamiento. El PAC de prueba y los datos fiscales compartidos permanecen como en Fase 25. No se admite un RFC emisor distinto por sede sin ampliar ese contrato.

Ventajas: integridad local de stock y caja, conservación de datos, consolidación administrativa autorizada y despliegue sencillo. Desventajas: base y capacidad compartidas, contexto transversal que debe incluirse en nuevas operaciones, bloqueo de producto conservador y necesidad de definir procesos de traslado entre sedes.

## Modelo físico adicional

V18 añade `sucursal_id BIGINT UNSIGNED NOT NULL DEFAULT 1` con FK a las tablas operativas listadas y reemplaza la PK de existencia por una compuesta. `producto.es_medicamento BOOLEAN NULL` distingue clasificación desconocida de falso.

`sucursal`: id PK, codigo VARCHAR(40) UNIQUE, nombre VARCHAR(120), activo BOOLEAN, version BIGINT, creado_por FK nullable para la semilla. `usuario_sucursal`: PK usuario/sucursal, permitido BOOLEAN. `sucursal_evento`: PK, FK sede/actor, datos JSON y fecha UTC.

`gasto_administrativo`: PK, FK sucursal/actor/original, fecha DATE local, categoria VARCHAR(80), concepto VARCHAR(160), importe DECIMAL(14,2), moneda CHAR(3), referencia VARCHAR(120), UUID único, huella SHA-256 y fecha UTC. Original con importe positivo y reversión con importe negativo, original_id UNIQUE evita dos reversiones. Solo se agregan filas por API; no hay PATCH/DELETE.

`reporte_exportacion`: PK, FK actor, tipo VARCHAR(30), filtros JSON, formato VARCHAR(8), filas INT, fecha UTC. Conserva qué se exportó, sin copiar datos personales.

## Antes de ampliar nuevamente

Revisar zonas horarias y monedas por sede (actualmente una zona configurada y moneda de caja compartida), traslados de inventario con doble movimiento transaccional, compras centralizadas, catálogos por sede, asignaciones/traslado de profesionales, aislamiento para organizaciones independientes. Estos puntos no se consideran implementados por añadir el filtro de sucursal.
