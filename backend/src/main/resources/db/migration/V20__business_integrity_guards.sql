-- Additive guards only. Existing duplicates/invalid rows must be reviewed, never deleted by this migration.
ALTER TABLE movimiento_stock ADD CONSTRAINT uq_stock_operacion_lote_tipo UNIQUE(operacion_id,lote_id,tipo);
ALTER TABLE notificacion ADD CONSTRAINT ck_notif_destinatario CHECK(
 (usuario_id IS NOT NULL AND destinatario=CONCAT('U',usuario_id)) OR
 (propietario_id IS NOT NULL AND destinatario=CONCAT('O',propietario_id))
),ADD CONSTRAINT ck_notif_tipo CHECK(tipo IN ('APPOINTMENT','VACCINE','DEWORMING','FOLLOW_UP','HOSPITALIZATION','LOW_STOCK','EXPIRY'));
ALTER TABLE notificacion_preferencia ADD CONSTRAINT ck_notif_pref_destinatario CHECK(
 (usuario_id IS NOT NULL AND destinatario=CONCAT('U',usuario_id)) OR
 (propietario_id IS NOT NULL AND destinatario=CONCAT('O',propietario_id))
),ADD CONSTRAINT ck_notif_pref_tipo CHECK(tipo IN ('APPOINTMENT','VACCINE','DEWORMING','FOLLOW_UP','HOSPITALIZATION','LOW_STOCK','EXPIRY'));
ALTER TABLE notificacion_regla ADD CONSTRAINT ck_notif_regla_tipo CHECK(tipo IN ('APPOINTMENT','VACCINE','DEWORMING','FOLLOW_UP','HOSPITALIZATION','LOW_STOCK','EXPIRY'));

ALTER TABLE caja ADD CONSTRAINT uq_caja_sucursal UNIQUE(id,sucursal_id);
ALTER TABLE turno_caja ADD CONSTRAINT fk_turno_caja_sucursal FOREIGN KEY(caja_id,sucursal_id) REFERENCES caja(id,sucursal_id);
ALTER TABLE movimiento_stock ADD CONSTRAINT fk_movimiento_saldo_sucursal FOREIGN KEY(lote_id,sucursal_id) REFERENCES existencia(lote_id,sucursal_id);
