ALTER TABLE mascota
  ADD sexo VARCHAR(16) NOT NULL DEFAULT 'UNKNOWN',
  ADD color VARCHAR(100) NULL,
  ADD microchip CHAR(15) CHARACTER SET ascii COLLATE ascii_bin NULL,
  ADD esterilizada BOOLEAN NULL,
  ADD observaciones VARCHAR(2000) NULL,
  ADD alergias VARCHAR(2000) NULL,
  ADD enfermedades_cronicas VARCHAR(2000) NULL,
  ADD CONSTRAINT uq_mascota_microchip UNIQUE (microchip),
  ADD CONSTRAINT ck_mascota_sexo CHECK (sexo IN ('MALE', 'FEMALE', 'UNKNOWN')),
  ADD CONSTRAINT ck_mascota_microchip CHECK (microchip IS NULL OR microchip REGEXP '^[0-9]{15}$');

CREATE TABLE mascota_peso (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  mascota_id BIGINT UNSIGNED NOT NULL,
  autor_id BIGINT UNSIGNED NOT NULL,
  kg DECIMAL(8,3) NOT NULL CHECK (kg > 0),
  medido_en DATETIME(6) NOT NULL,
  contexto VARCHAR(160) NOT NULL,
  FOREIGN KEY (mascota_id) REFERENCES mascota(id),
  FOREIGN KEY (autor_id) REFERENCES usuario(id),
  KEY ix_peso_fecha (mascota_id, medido_en, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE mascota_foto (
  mascota_id BIGINT UNSIGNED NOT NULL PRIMARY KEY,
  actualizado_por BIGINT UNSIGNED NOT NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  contenido MEDIUMBLOB NOT NULL,
  FOREIGN KEY (mascota_id) REFERENCES mascota(id),
  FOREIGN KEY (actualizado_por) REFERENCES usuario(id)
) ENGINE=InnoDB;

CREATE TABLE veterinario (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  usuario_id BIGINT UNSIGNED NOT NULL,
  registro_profesional VARCHAR(80) NULL,
  activo BOOLEAN NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_veterinario_1 (usuario_id),
  CONSTRAINT fk_veterinario_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_veterinario_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_veterinario_3 FOREIGN KEY (usuario_id) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE expediente (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  mascota_id BIGINT UNSIGNED NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_expediente_1 (mascota_id),
  UNIQUE KEY uq_expediente_2 (id,mascota_id),
  CONSTRAINT fk_expediente_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_expediente_2 FOREIGN KEY (mascota_id) REFERENCES mascota (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO expediente (mascota_id, creado_por)
SELECT id, creado_por FROM mascota;

CREATE TABLE cita (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  mascota_id BIGINT UNSIGNED NOT NULL,
  veterinario_id BIGINT UNSIGNED NOT NULL,
  inicio DATETIME(6) NOT NULL,
  fin DATETIME(6) NOT NULL,
  motivo VARCHAR(255) NOT NULL,
  estado ENUM('PROGRAMADA', 'CONFIRMADA', 'LLEGO', 'ATENDIDA', 'CANCELADA', 'INASISTENCIA') NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_cita_1 (id,mascota_id),
  KEY ix_cita_2 (veterinario_id,estado,inicio,fin),
  KEY ix_cita_3 (inicio,estado),
  CONSTRAINT ck_cita_4 CHECK (fin > inicio),
  CONSTRAINT fk_cita_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_cita_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_cita_3 FOREIGN KEY (mascota_id) REFERENCES mascota (id),
  CONSTRAINT fk_cita_4 FOREIGN KEY (veterinario_id) REFERENCES veterinario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE consulta (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  expediente_id BIGINT UNSIGNED NOT NULL,
  mascota_id BIGINT UNSIGNED NOT NULL,
  cita_id BIGINT UNSIGNED NULL,
  veterinario_id BIGINT UNSIGNED NOT NULL,
  motivo TEXT NOT NULL,
  hallazgos TEXT NULL,
  evaluacion TEXT NULL,
  plan TEXT NULL,
  cerrado_en DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_consulta_1 (cita_id),
  KEY ix_consulta_2 (expediente_id,creado_en),
  CONSTRAINT ck_consulta_3 CHECK (cerrado_en IS NULL OR (evaluacion IS NOT NULL AND plan IS NOT NULL)),
  CONSTRAINT fk_consulta_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_consulta_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_consulta_3 FOREIGN KEY (veterinario_id) REFERENCES veterinario (id),
  CONSTRAINT fk_consulta_4 FOREIGN KEY (expediente_id, mascota_id) REFERENCES expediente (id, mascota_id),
  CONSTRAINT fk_consulta_5 FOREIGN KEY (cita_id, mascota_id) REFERENCES cita (id, mascota_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE consulta_acceso (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  consulta_id BIGINT UNSIGNED NOT NULL,
  usuario_id BIGINT UNSIGNED NOT NULL,
  revocado_en DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_consulta_acceso_1 (consulta_id,usuario_id),
  CONSTRAINT fk_consulta_acceso_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_consulta_acceso_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_consulta_acceso_3 FOREIGN KEY (consulta_id) REFERENCES consulta (id),
  CONSTRAINT fk_consulta_acceso_4 FOREIGN KEY (usuario_id) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE producto (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  sku VARCHAR(80) NOT NULL,
  nombre VARCHAR(255) NOT NULL,
  unidad VARCHAR(80) NOT NULL,
  minimo DECIMAL(18,6) NOT NULL,
  control_lote BOOLEAN NOT NULL,
  requiere_receta BOOLEAN NOT NULL,
  archivado_en DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_producto_1 (sku),
  KEY ix_producto_2 (nombre),
  CONSTRAINT ck_producto_3 CHECK (minimo >= 0),
  CONSTRAINT fk_producto_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_producto_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE lote (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  producto_id BIGINT UNSIGNED NOT NULL,
  codigo VARCHAR(80) NOT NULL,
  caduca_en DATE NULL,
  tipo ENUM('PROPIO', 'EXTERNO', 'SIN_LOTE') NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_lote_1 (producto_id,tipo,codigo),
  UNIQUE KEY uq_lote_2 (id,producto_id),
  KEY ix_lote_3 (caduca_en),
  CONSTRAINT ck_lote_4 CHECK (tipo <> 'PROPIO' OR caduca_en IS NOT NULL),
  CONSTRAINT fk_lote_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_lote_2 FOREIGN KEY (producto_id) REFERENCES producto (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE aplicacion (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  consulta_id BIGINT UNSIGNED NOT NULL,
  producto_id BIGINT UNSIGNED NOT NULL,
  lote_id BIGINT UNSIGNED NULL,
  veterinario_id BIGINT UNSIGNED NOT NULL,
  tipo ENUM('VACUNA', 'DESPARASITACION') NOT NULL,
  origen ENUM('PROPIO', 'EXTERNO') NOT NULL,
  aplicado_en DATETIME(6) NOT NULL,
  dosis DECIMAL(18,6) NULL,
  unidad VARCHAR(80) NULL,
  via VARCHAR(80) NULL,
  proxima_fecha DATE NULL,
  seguimiento_de_id BIGINT UNSIGNED NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_aplicacion_1 (seguimiento_de_id),
  KEY ix_aplicacion_2 (tipo,proxima_fecha),
  CONSTRAINT ck_aplicacion_3 CHECK ((tipo <> 'VACUNA' AND origen <> 'PROPIO') OR lote_id IS NOT NULL),
  CONSTRAINT ck_aplicacion_4 CHECK (tipo <> 'DESPARASITACION' OR (dosis IS NOT NULL AND dosis > 0 AND unidad IS NOT NULL AND via IS NOT NULL)),
  CONSTRAINT fk_aplicacion_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_aplicacion_2 FOREIGN KEY (consulta_id) REFERENCES consulta (id),
  CONSTRAINT fk_aplicacion_3 FOREIGN KEY (producto_id) REFERENCES producto (id),
  CONSTRAINT fk_aplicacion_4 FOREIGN KEY (veterinario_id) REFERENCES veterinario (id),
  CONSTRAINT fk_aplicacion_5 FOREIGN KEY (seguimiento_de_id) REFERENCES aplicacion (id),
  CONSTRAINT fk_aplicacion_6 FOREIGN KEY (lote_id, producto_id) REFERENCES lote (id, producto_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO especie (nombre, activo) VALUES ('Perro', TRUE), ('Gato', TRUE), ('Conejo', TRUE), ('Otra', TRUE)
ON DUPLICATE KEY UPDATE nombre = especie.nombre;

INSERT INTO raza (especie_id, nombre, activo)
SELECT e.id, r.nombre, TRUE FROM especie e
JOIN (
  SELECT 'Perro' AS especie, 'Mestizo' AS nombre UNION ALL SELECT 'Perro','Labrador retriever'
  UNION ALL SELECT 'Perro','Chihuahua' UNION ALL SELECT 'Gato','Doméstico de pelo corto'
  UNION ALL SELECT 'Gato','Siamés' UNION ALL SELECT 'Conejo','Belier'
) r ON r.especie = e.nombre
ON DUPLICATE KEY UPDATE nombre = raza.nombre;

INSERT INTO permiso (codigo) VALUES ('PETS_READ'), ('PETS_READ_ASSIGNED'), ('PETS_WRITE'), ('PETS_ARCHIVE'), ('PETS_CLINICAL'), ('PETS_MEASURE')
ON DUPLICATE KEY UPDATE codigo = permiso.codigo;
INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM rol r CROSS JOIN permiso p
WHERE ((r.codigo = 'RECEPTIONIST' AND p.codigo IN ('PETS_READ','PETS_WRITE','PETS_ARCHIVE'))
    OR (r.codigo = 'VETERINARIAN' AND p.codigo IN ('PETS_READ','PETS_CLINICAL','PETS_MEASURE'))
    OR (r.codigo = 'ASSISTANT' AND p.codigo IN ('PETS_READ_ASSIGNED','PETS_MEASURE')))
AND NOT EXISTS (SELECT 1 FROM rol_permiso rp WHERE rp.rol_id = r.id AND rp.permiso_id = p.id);
