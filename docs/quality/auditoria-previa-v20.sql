-- SOLO LECTURA. Ejecutar con permisos adecuados antes de desplegar V20 en una base existente.
-- Revisar resultados; este archivo no elimina, modifica ni compensa datos.
SELECT operacion_id,lote_id,tipo,COUNT(*) repeticiones FROM movimiento_stock GROUP BY operacion_id,lote_id,tipo HAVING COUNT(*)>1;
SELECT t.id,t.sucursal_id,c.sucursal_id sucursal_caja FROM turno_caja t JOIN caja c ON c.id=t.caja_id WHERE t.sucursal_id<>c.sucursal_id;
SELECT m.id,m.lote_id,m.sucursal_id FROM movimiento_stock m LEFT JOIN existencia e ON e.lote_id=m.lote_id AND e.sucursal_id=m.sucursal_id WHERE e.lote_id IS NULL;
SELECT id,destinatario,usuario_id,propietario_id FROM notificacion WHERE NOT ((usuario_id IS NOT NULL AND destinatario=CONCAT('U',usuario_id)) OR (propietario_id IS NOT NULL AND destinatario=CONCAT('O',propietario_id)));
SELECT destinatario,usuario_id,propietario_id FROM notificacion_preferencia WHERE NOT ((usuario_id IS NOT NULL AND destinatario=CONCAT('U',usuario_id)) OR (propietario_id IS NOT NULL AND destinatario=CONCAT('O',propietario_id)));
SELECT id,tipo FROM notificacion WHERE tipo NOT IN ('APPOINTMENT','VACCINE','DEWORMING','FOLLOW_UP','HOSPITALIZATION','LOW_STOCK','EXPIRY');
SELECT sucursal_id,tipo,canal FROM notificacion_regla WHERE tipo NOT IN ('APPOINTMENT','VACCINE','DEWORMING','FOLLOW_UP','HOSPITALIZATION','LOW_STOCK','EXPIRY');
SELECT sucursal_id,destinatario,tipo,canal FROM notificacion_preferencia WHERE tipo NOT IN ('APPOINTMENT','VACCINE','DEWORMING','FOLLOW_UP','HOSPITALIZATION','LOW_STOCK','EXPIRY');

-- Comprobaciones adicionales del dominio: no son reparaciones ni condiciones nuevas de la migración.
SELECT e.lote_id,e.sucursal_id,e.cantidad,COALESCE(SUM(m.delta),0) saldo_movimientos
 FROM existencia e LEFT JOIN movimiento_stock m ON m.lote_id=e.lote_id AND m.sucursal_id=e.sucursal_id
 GROUP BY e.lote_id,e.sucursal_id,e.cantidad HAVING e.cantidad<>COALESCE(SUM(m.delta),0);
SELECT r.id,r.propietario_id FROM responsabilidad r LEFT JOIN propietario p ON p.id=r.propietario_id WHERE p.id IS NULL;
SELECT c.id,c.mascota_id FROM consulta c LEFT JOIN mascota m ON m.id=c.mascota_id WHERE m.id IS NULL;
SELECT r.id,r.veterinario_id FROM receta_version r LEFT JOIN veterinario v ON v.id=r.veterinario_id WHERE v.id IS NULL;
SELECT a.id cita_a,b.id cita_b,a.veterinario_id FROM cita a JOIN cita b ON a.veterinario_id=b.veterinario_id AND a.id<b.id
 AND a.inicio<b.fin AND a.fin>b.inicio WHERE a.estado IN ('PENDING','CONFIRMED','CHECKED_IN','IN_PROGRESS') AND b.estado IN ('PENDING','CONFIRMED','CHECKED_IN','IN_PROGRESS');
SELECT jaula_id,COUNT(*) FROM hospitalizacion_estancia WHERE fin IS NULL GROUP BY jaula_id HAVING COUNT(*)>1;
SELECT usuario_id,COUNT(*) FROM turno_caja WHERE estado='OPEN' GROUP BY usuario_id HAVING COUNT(*)>1;
SELECT c.id,c.venta_id FROM comprobante_fiscal c LEFT JOIN venta v ON v.id=c.venta_id WHERE v.id IS NULL;
