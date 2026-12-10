CREATE TABLE cirugia (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  consulta_id BIGINT UNSIGNED NOT NULL,
  mascota_id BIGINT UNSIGNED NOT NULL,
  veterinario_id BIGINT UNSIGNED NOT NULL,
  procedimiento VARCHAR(255) NOT NULL,
  inicio_programado DATETIME(6) NOT NULL,
  fin_programado DATETIME(6) NOT NULL,
  estado VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED'
    CHECK(estado IN ('SCHEDULED','IN_PROGRESS','COMPLETED','CANCELLED')),
  iniciado_en DATETIME(6) NULL,
  terminado_en DATETIME(6) NULL,
  version BIGINT NOT NULL DEFAULT 0,
  creado_por BIGINT UNSIGNED NOT NULL,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  KEY ix_cirugia_agenda(veterinario_id,estado,inicio_programado,fin_programado),
  KEY ix_cirugia_historial(mascota_id,creado_en,id),
  FOREIGN KEY(consulta_id,mascota_id) REFERENCES consulta(id,mascota_id),
  FOREIGN KEY(veterinario_id) REFERENCES veterinario(id),
  FOREIGN KEY(creado_por) REFERENCES usuario(id),
  CHECK(fin_programado>inicio_programado)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE cirugia_equipo (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  cirugia_id BIGINT UNSIGNED NOT NULL,
  usuario_id BIGINT UNSIGNED NOT NULL,
  funcion VARCHAR(80) NOT NULL,
  asignado_por BIGINT UNSIGNED NOT NULL,
  asignado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  revocado_por BIGINT UNSIGNED NULL,
  revocado_en DATETIME(6) NULL,
  integrante_activo BIGINT UNSIGNED GENERATED ALWAYS AS (IF(revocado_en IS NULL,usuario_id,NULL)) STORED,
  UNIQUE KEY uq_equipo_activo(cirugia_id,integrante_activo),
  FOREIGN KEY(cirugia_id) REFERENCES cirugia(id),
  FOREIGN KEY(usuario_id) REFERENCES usuario(id),
  FOREIGN KEY(asignado_por) REFERENCES usuario(id),
  FOREIGN KEY(revocado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE cirugia_evento (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  cirugia_id BIGINT UNSIGNED NOT NULL,
  tipo VARCHAR(30) NOT NULL,
  ocurrido_en DATETIME(6) NOT NULL,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NOT NULL,
  datos JSON NOT NULL,
  KEY ix_cirugia_evento(cirugia_id,id),
  FOREIGN KEY(cirugia_id) REFERENCES cirugia(id),
  FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE cirugia_documento (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  cirugia_id BIGINT UNSIGNED NOT NULL,
  categoria VARCHAR(20) NOT NULL CHECK(categoria IN ('ATTACHMENT','CONSENT')),
  nombre VARCHAR(120) NOT NULL,
  tipo VARCHAR(32) NOT NULL,
  datos MEDIUMBLOB NOT NULL,
  firmado_por VARCHAR(160) NULL,
  firmado_en DATETIME(6) NULL,
  creado_por BIGINT UNSIGNED NOT NULL,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  KEY ix_cirugia_documento(cirugia_id,id),
  FOREIGN KEY(cirugia_id) REFERENCES cirugia(id),
  FOREIGN KEY(creado_por) REFERENCES usuario(id),
  CHECK(OCTET_LENGTH(datos) BETWEEN 1 AND 2097152),
  CHECK(categoria<>'CONSENT' OR (firmado_por IS NOT NULL AND firmado_en IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO permiso(codigo) VALUES ('SURGERY_READ'),('SURGERY_WRITE'),('SURGERY_CARE')
ON DUPLICATE KEY UPDATE codigo=permiso.codigo;
INSERT INTO rol_permiso(rol_id,permiso_id)
SELECT r.id,p.id FROM rol r CROSS JOIN permiso p
WHERE ((r.codigo='VETERINARIAN' AND p.codigo IN ('SURGERY_READ','SURGERY_WRITE','SURGERY_CARE'))
 OR (r.codigo='ASSISTANT' AND p.codigo IN ('SURGERY_READ','SURGERY_CARE')))
AND NOT EXISTS(SELECT 1 FROM rol_permiso rp WHERE rp.rol_id=r.id AND rp.permiso_id=p.id);
