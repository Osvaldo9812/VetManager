CREATE TABLE clinica_receta (
  id TINYINT UNSIGNED PRIMARY KEY CHECK (id=1),
  nombre VARCHAR(160) NOT NULL,
  direccion VARCHAR(500) NOT NULL,
  contacto VARCHAR(255) NOT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  actualizado_por BIGINT UNSIGNED NOT NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  FOREIGN KEY (actualizado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE receta (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  consulta_id BIGINT UNSIGNED NOT NULL,
  creado_por BIGINT UNSIGNED NOT NULL,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (consulta_id) REFERENCES consulta(id),
  FOREIGN KEY (creado_por) REFERENCES usuario(id),
  KEY ix_receta_consulta (consulta_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE receta_version (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  receta_id BIGINT UNSIGNED NOT NULL,
  numero INT UNSIGNED NOT NULL CHECK (numero>0),
  veterinario_id BIGINT UNSIGNED NOT NULL,
  creado_por BIGINT UNSIGNED NOT NULL,
  emitido_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  motivo_cambio VARCHAR(255) NULL,
  instantanea JSON NOT NULL,
  pdf MEDIUMBLOB NOT NULL,
  UNIQUE KEY uq_receta_version_numero (receta_id,numero),
  FOREIGN KEY (receta_id) REFERENCES receta(id),
  FOREIGN KEY (veterinario_id) REFERENCES veterinario(id),
  FOREIGN KEY (creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE receta_tratamiento (
  version_id BIGINT UNSIGNED PRIMARY KEY,
  indicaciones TEXT NOT NULL,
  FOREIGN KEY (version_id) REFERENCES receta_version(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE receta_indicacion (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  version_id BIGINT UNSIGNED NOT NULL,
  orden INT NOT NULL,
  medicamento VARCHAR(255) NOT NULL,
  dosis DECIMAL(18,6) NOT NULL CHECK (dosis>0),
  unidad VARCHAR(80) NOT NULL,
  via VARCHAR(80) NOT NULL,
  frecuencia VARCHAR(255) NOT NULL,
  duracion_instruccion VARCHAR(255) NOT NULL,
  inicio DATE NULL,
  fin DATE NULL,
  indicaciones TEXT NULL,
  UNIQUE KEY uq_receta_indicacion_orden (version_id,orden),
  FOREIGN KEY (version_id) REFERENCES receta_version(id),
  CHECK (fin IS NULL OR (inicio IS NOT NULL AND fin>=inicio))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO permiso(codigo) VALUES ('PRESCRIPTION_READ'),('PRESCRIPTION_WRITE'),('PRESCRIPTION_CONFIG')
ON DUPLICATE KEY UPDATE codigo=permiso.codigo;
INSERT INTO rol_permiso(rol_id,permiso_id)
SELECT r.id,p.id FROM rol r CROSS JOIN permiso p
WHERE ((r.codigo='VETERINARIAN' AND p.codigo IN ('PRESCRIPTION_READ','PRESCRIPTION_WRITE'))
 OR (r.codigo='ADMIN' AND p.codigo='PRESCRIPTION_CONFIG'))
AND NOT EXISTS(SELECT 1 FROM rol_permiso rp WHERE rp.rol_id=r.id AND rp.permiso_id=p.id);
