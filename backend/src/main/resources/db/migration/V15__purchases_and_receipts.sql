CREATE TABLE orden_compra (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,proveedor_id BIGINT UNSIGNED NOT NULL,
 proveedor_nombre VARCHAR(160) NOT NULL,moneda CHAR(3) CHARACTER SET ascii NOT NULL,
 estado VARCHAR(24) NOT NULL CHECK(estado IN ('DRAFT','SUBMITTED','PARTIALLY_RECEIVED','RECEIVED','CANCELLED')),
 notas VARCHAR(2000) NOT NULL,version BIGINT NOT NULL DEFAULT 0,
 creado_por BIGINT UNSIGNED NOT NULL,actualizado_por BIGINT UNSIGNED NOT NULL,
 creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(proveedor_id) REFERENCES proveedor(id),FOREIGN KEY(creado_por) REFERENCES usuario(id),
 FOREIGN KEY(actualizado_por) REFERENCES usuario(id),KEY ix_orden_estado(estado,id),KEY ix_orden_proveedor(proveedor_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE orden_compra_linea (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,orden_id BIGINT UNSIGNED NOT NULL,producto_id BIGINT UNSIGNED NOT NULL,
 producto_nombre VARCHAR(255) NOT NULL,sku VARCHAR(80) NOT NULL,unidad VARCHAR(80) NOT NULL,control_lote BOOLEAN NOT NULL,
 cantidad DECIMAL(18,6) NOT NULL CHECK(cantidad>0),costo DECIMAL(18,6) NOT NULL CHECK(costo>=0),
 recibida DECIMAL(18,6) NOT NULL DEFAULT 0,
 CONSTRAINT ck_orden_recibida CHECK(recibida>=0 AND recibida<=cantidad),
 UNIQUE KEY uq_orden_producto(orden_id,producto_id),UNIQUE KEY uq_linea_orden(id,orden_id),
 FOREIGN KEY(orden_id) REFERENCES orden_compra(id),FOREIGN KEY(producto_id) REFERENCES producto(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE compra_operacion (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,orden_id BIGINT UNSIGNED NOT NULL,
 tipo VARCHAR(16) NOT NULL,huella CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 creado_por BIGINT UNSIGNED NOT NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(orden_id) REFERENCES orden_compra(id),FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE recepcion_compra (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,orden_id BIGINT UNSIGNED NOT NULL,
 operacion_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,motivo VARCHAR(255) NOT NULL,
 creado_por BIGINT UNSIGNED NOT NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 UNIQUE KEY uq_recepcion_orden(id,orden_id),FOREIGN KEY(orden_id) REFERENCES orden_compra(id),
 FOREIGN KEY(operacion_id) REFERENCES compra_operacion(id),FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE recepcion_compra_linea (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,recepcion_id BIGINT UNSIGNED NOT NULL,orden_id BIGINT UNSIGNED NOT NULL,
 orden_linea_id BIGINT UNSIGNED NOT NULL,movimiento_id BIGINT UNSIGNED NOT NULL UNIQUE,
 cantidad DECIMAL(18,6) NOT NULL CHECK(cantidad>0),costo DECIMAL(18,6) NOT NULL CHECK(costo>=0),
 devuelta DECIMAL(18,6) NOT NULL DEFAULT 0,
 CONSTRAINT ck_recepcion_devuelta CHECK(devuelta>=0 AND devuelta<=cantidad),
 FOREIGN KEY(recepcion_id,orden_id) REFERENCES recepcion_compra(id,orden_id),
 FOREIGN KEY(orden_linea_id,orden_id) REFERENCES orden_compra_linea(id,orden_id),
 FOREIGN KEY(movimiento_id) REFERENCES movimiento_stock(id),KEY ix_recepcion_linea(orden_linea_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE devolucion_compra (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,orden_id BIGINT UNSIGNED NOT NULL,
 operacion_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,motivo VARCHAR(255) NOT NULL,
 creado_por BIGINT UNSIGNED NOT NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(orden_id) REFERENCES orden_compra(id),FOREIGN KEY(operacion_id) REFERENCES compra_operacion(id),
 FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE devolucion_compra_linea (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,devolucion_id BIGINT UNSIGNED NOT NULL,
 recepcion_linea_id BIGINT UNSIGNED NOT NULL,movimiento_id BIGINT UNSIGNED NOT NULL UNIQUE,
 cantidad DECIMAL(18,6) NOT NULL CHECK(cantidad>0),costo DECIMAL(18,6) NOT NULL CHECK(costo>=0),
 FOREIGN KEY(devolucion_id) REFERENCES devolucion_compra(id),
 FOREIGN KEY(recepcion_linea_id) REFERENCES recepcion_compra_linea(id),FOREIGN KEY(movimiento_id) REFERENCES movimiento_stock(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE compra_evento (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,orden_id BIGINT UNSIGNED NOT NULL,tipo VARCHAR(16) NOT NULL,
 detalle JSON NOT NULL,creado_por BIGINT UNSIGNED NOT NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(orden_id) REFERENCES orden_compra(id),FOREIGN KEY(creado_por) REFERENCES usuario(id),
 KEY ix_compra_evento(orden_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO permiso(codigo) VALUES ('PURCHASE_READ'),('PURCHASE_WRITE'),('PURCHASE_RECEIVE'),('PURCHASE_RETURN'),('SUPPLIERS_WRITE')
ON DUPLICATE KEY UPDATE codigo=permiso.codigo;
INSERT INTO rol_permiso(rol_id,permiso_id)
SELECT r.id,p.id FROM rol r CROSS JOIN permiso p WHERE r.codigo IN ('ADMIN','PHARMACIST')
AND p.codigo IN ('PURCHASE_READ','PURCHASE_WRITE','PURCHASE_RECEIVE','PURCHASE_RETURN','SUPPLIERS_WRITE')
AND NOT EXISTS(SELECT 1 FROM rol_permiso rp WHERE rp.rol_id=r.id AND rp.permiso_id=p.id);
