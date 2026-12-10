CREATE TABLE sucursal (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,codigo VARCHAR(40) NOT NULL UNIQUE,nombre VARCHAR(120) NOT NULL,
 activo BOOLEAN NOT NULL DEFAULT TRUE,version BIGINT NOT NULL DEFAULT 0,creado_por BIGINT UNSIGNED NULL,
 FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO sucursal(id,codigo,nombre) VALUES(1,'ORIGINAL','Clínica original');
CREATE TABLE usuario_sucursal (
 usuario_id BIGINT UNSIGNED NOT NULL,sucursal_id BIGINT UNSIGNED NOT NULL,permitido BOOLEAN NOT NULL,
 PRIMARY KEY(usuario_id,sucursal_id),FOREIGN KEY(usuario_id) REFERENCES usuario(id),FOREIGN KEY(sucursal_id) REFERENCES sucursal(id)
) ENGINE=InnoDB;
CREATE TABLE sucursal_evento (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,sucursal_id BIGINT UNSIGNED NOT NULL,creado_por BIGINT UNSIGNED NOT NULL,
 datos JSON NOT NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(sucursal_id) REFERENCES sucursal(id),FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB;
ALTER TABLE mascota ADD sucursal_id BIGINT UNSIGNED NOT NULL DEFAULT 1,ADD FOREIGN KEY(sucursal_id) REFERENCES sucursal(id),ADD INDEX ix_reporte_paciente(sucursal_id,creado_en);
ALTER TABLE cita ADD sucursal_id BIGINT UNSIGNED NOT NULL DEFAULT 1,ADD FOREIGN KEY(sucursal_id) REFERENCES sucursal(id),ADD INDEX ix_reporte_cita(sucursal_id,inicio,estado);
ALTER TABLE consulta ADD sucursal_id BIGINT UNSIGNED NOT NULL DEFAULT 1,ADD FOREIGN KEY(sucursal_id) REFERENCES sucursal(id),ADD INDEX ix_reporte_consulta(sucursal_id,creado_en,veterinario_id);
ALTER TABLE aplicacion ADD sucursal_id BIGINT UNSIGNED NOT NULL DEFAULT 1,ADD FOREIGN KEY(sucursal_id) REFERENCES sucursal(id),ADD INDEX ix_reporte_aplicacion(sucursal_id,aplicado_en,tipo);
ALTER TABLE producto ADD es_medicamento BOOLEAN NULL;
ALTER TABLE venta ADD sucursal_id BIGINT UNSIGNED NOT NULL DEFAULT 1,ADD FOREIGN KEY(sucursal_id) REFERENCES sucursal(id),ADD INDEX ix_reporte_venta(sucursal_id,confirmado_en);
ALTER TABLE caja ADD sucursal_id BIGINT UNSIGNED NOT NULL DEFAULT 1,ADD FOREIGN KEY(sucursal_id) REFERENCES sucursal(id);
ALTER TABLE turno_caja ADD sucursal_id BIGINT UNSIGNED NOT NULL DEFAULT 1,ADD FOREIGN KEY(sucursal_id) REFERENCES sucursal(id);
ALTER TABLE orden_compra ADD sucursal_id BIGINT UNSIGNED NOT NULL DEFAULT 1,ADD FOREIGN KEY(sucursal_id) REFERENCES sucursal(id);
ALTER TABLE movimiento_stock ADD sucursal_id BIGINT UNSIGNED NOT NULL DEFAULT 1,ADD FOREIGN KEY(sucursal_id) REFERENCES sucursal(id),
 ADD INDEX ix_reporte_stock(sucursal_id,creado_en,lote_id);
ALTER TABLE existencia ADD sucursal_id BIGINT UNSIGNED NOT NULL DEFAULT 1,ADD FOREIGN KEY(sucursal_id) REFERENCES sucursal(id),
 DROP PRIMARY KEY,ADD PRIMARY KEY(lote_id,sucursal_id);
CREATE TABLE gasto_administrativo (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,sucursal_id BIGINT UNSIGNED NOT NULL,fecha DATE NOT NULL,
 categoria VARCHAR(80) NOT NULL,concepto VARCHAR(160) NOT NULL,importe DECIMAL(14,2) NOT NULL,moneda CHAR(3) NOT NULL,
 referencia VARCHAR(120) NOT NULL,original_id BIGINT UNSIGNED NULL UNIQUE,
 operacion_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,huella CHAR(64) NOT NULL,
 creado_por BIGINT UNSIGNED NOT NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(sucursal_id) REFERENCES sucursal(id),FOREIGN KEY(original_id) REFERENCES gasto_administrativo(id),FOREIGN KEY(creado_por) REFERENCES usuario(id),
 CHECK((original_id IS NULL AND importe>0) OR (original_id IS NOT NULL AND importe<0)),
 KEY ix_reporte_gasto(sucursal_id,fecha)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE reporte_exportacion (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,creado_por BIGINT UNSIGNED NOT NULL,tipo VARCHAR(30) NOT NULL,
 filtros JSON NOT NULL,formato VARCHAR(8) NOT NULL,filas INT NOT NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB;
CREATE INDEX ix_reporte_reembolso ON reembolso(creado_en,venta_id);
CREATE INDEX ix_reporte_pago ON pago(creado_en,turno_id);
CREATE INDEX ix_reporte_venta_linea ON venta_linea(venta_id,tipo,producto_id);
INSERT INTO permiso(codigo) VALUES('REPORT_PATIENTS'),('REPORT_CLINICAL'),('REPORT_APPOINTMENTS'),('REPORT_INVENTORY'),('REPORT_MEDICINES'),
 ('REPORT_FINANCE'),('REPORT_STAFF'),('REPORT_EXPORT'),('EXPENSE_WRITE'),('BRANCH_MANAGE'),('BRANCH_ALL')
ON DUPLICATE KEY UPDATE codigo=permiso.codigo;
INSERT INTO rol_permiso(rol_id,permiso_id) SELECT r.id,p.id FROM rol r CROSS JOIN permiso p WHERE
 (r.codigo='ADMIN' AND p.codigo IN ('REPORT_PATIENTS','REPORT_CLINICAL','REPORT_APPOINTMENTS','REPORT_INVENTORY','REPORT_MEDICINES','REPORT_FINANCE','REPORT_STAFF','REPORT_EXPORT','EXPENSE_WRITE','BRANCH_MANAGE','BRANCH_ALL'))
 OR (r.codigo='VETERINARIAN' AND p.codigo IN ('REPORT_PATIENTS','REPORT_CLINICAL','REPORT_APPOINTMENTS'))
 OR (r.codigo='RECEPTIONIST' AND p.codigo IN ('REPORT_PATIENTS','REPORT_APPOINTMENTS'))
 OR (r.codigo='ASSISTANT' AND p.codigo='REPORT_APPOINTMENTS')
 OR (r.codigo='PHARMACIST' AND p.codigo IN ('REPORT_INVENTORY','REPORT_MEDICINES'));
