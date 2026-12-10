CREATE TABLE propietario (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  nombre VARCHAR(120) NOT NULL,
  apellidos VARCHAR(160) NOT NULL,
  telefono VARCHAR(15) NULL,
  correo VARCHAR(254) NULL,
  direccion VARCHAR(255) NULL,
  emergencia_nombre VARCHAR(160) NULL,
  emergencia_telefono VARCHAR(15) NULL,
  archivado_en DATETIME(6) NULL,
  KEY ix_propietario_nombre (nombre, apellidos),
  KEY ix_propietario_telefono (telefono),
  KEY ix_propietario_correo (correo),
  KEY ix_propietario_estado_registro (archivado_en, creado_en, id),
  CONSTRAINT ck_propietario_emergencia CHECK ((emergencia_nombre IS NULL) = (emergencia_telefono IS NULL)),
  CONSTRAINT fk_propietario_creador FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_propietario_editor FOREIGN KEY (actualizado_por) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE propietario_guardia (
  id TINYINT UNSIGNED NOT NULL PRIMARY KEY
) ENGINE=InnoDB;
INSERT INTO propietario_guardia (id) VALUES (1);

INSERT INTO permiso (codigo) VALUES ('OWNERS_READ'), ('OWNERS_WRITE'), ('OWNERS_ARCHIVE')
ON DUPLICATE KEY UPDATE codigo = permiso.codigo;

INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM rol r CROSS JOIN permiso p
WHERE r.codigo = 'RECEPTIONIST' AND p.codigo IN ('OWNERS_READ', 'OWNERS_WRITE', 'OWNERS_ARCHIVE')
AND NOT EXISTS (SELECT 1 FROM rol_permiso rp WHERE rp.rol_id = r.id AND rp.permiso_id = p.id);

-- Catálogo de especies
CREATE TABLE especie (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  nombre VARCHAR(80) NOT NULL,
  activo BOOLEAN NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_especie_1 (nombre),
  CONSTRAINT fk_especie_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_especie_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Catálogo opcional por especie
CREATE TABLE raza (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  especie_id BIGINT UNSIGNED NOT NULL,
  nombre VARCHAR(80) NOT NULL,
  activo BOOLEAN NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_raza_1 (especie_id,nombre),
  UNIQUE KEY uq_raza_2 (id,especie_id),
  CONSTRAINT fk_raza_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_raza_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_raza_3 FOREIGN KEY (especie_id) REFERENCES especie (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Identidad clínica y administrativa
CREATE TABLE mascota (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  codigo VARCHAR(80) NOT NULL,
  nombre VARCHAR(255) NOT NULL,
  especie_id BIGINT UNSIGNED NOT NULL,
  raza_id BIGINT UNSIGNED NULL,
  nacimiento DATE NULL,
  precision_nacimiento ENUM('EXACTA', 'ESTIMADA', 'DESCONOCIDA') NOT NULL,
  archivado_en DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_mascota_1 (codigo),
  KEY ix_mascota_2 (nombre),
  CONSTRAINT ck_mascota_3 CHECK ((precision_nacimiento = 'DESCONOCIDA') = (nacimiento IS NULL)),
  CONSTRAINT fk_mascota_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_mascota_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_mascota_3 FOREIGN KEY (especie_id) REFERENCES especie (id),
  CONSTRAINT fk_mascota_4 FOREIGN KEY (raza_id, especie_id) REFERENCES raza (id, especie_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Historial de responsable principal
CREATE TABLE responsabilidad (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  mascota_id BIGINT UNSIGNED NOT NULL,
  propietario_id BIGINT UNSIGNED NOT NULL,
  desde DATETIME(6) NOT NULL,
  hasta DATETIME(6) NULL,
  vigente BIGINT UNSIGNED GENERATED ALWAYS AS (IF(hasta IS NULL, mascota_id, NULL)) STORED,
  PRIMARY KEY (id),
  UNIQUE KEY uq_responsabilidad_1 (vigente),
  KEY ix_responsabilidad_2 (mascota_id,desde),
  KEY ix_responsabilidad_3 (propietario_id,hasta),
  CONSTRAINT ck_responsabilidad_4 CHECK (hasta IS NULL OR hasta > desde),
  CONSTRAINT fk_responsabilidad_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_responsabilidad_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_responsabilidad_3 FOREIGN KEY (mascota_id) REFERENCES mascota (id),
  CONSTRAINT fk_responsabilidad_4 FOREIGN KEY (propietario_id) REFERENCES propietario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
