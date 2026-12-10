CREATE TABLE producto_preventivo (
  producto_id BIGINT UNSIGNED PRIMARY KEY,
  tipo VARCHAR(20) NOT NULL CHECK (tipo IN ('VACUNA','DESPARASITACION')),
  fabricante VARCHAR(160) NOT NULL,
  FOREIGN KEY (producto_id) REFERENCES producto(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE aplicacion
  ADD COLUMN fabricante VARCHAR(160) NULL,
  ADD COLUMN observaciones TEXT NULL;

INSERT INTO permiso(codigo) VALUES ('PREVENTIVE_READ'),('PREVENTIVE_WRITE'),('PREVENTIVE_CONFIG')
ON DUPLICATE KEY UPDATE codigo=permiso.codigo;
INSERT INTO rol_permiso(rol_id,permiso_id)
SELECT r.id,p.id FROM rol r CROSS JOIN permiso p
WHERE ((r.codigo='VETERINARIAN' AND p.codigo IN ('PREVENTIVE_READ','PREVENTIVE_WRITE'))
 OR (r.codigo='ADMIN' AND p.codigo='PREVENTIVE_CONFIG'))
AND NOT EXISTS (SELECT 1 FROM rol_permiso rp WHERE rp.rol_id=r.id AND rp.permiso_id=p.id);
