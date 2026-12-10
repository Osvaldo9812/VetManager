ALTER TABLE consulta ADD UNIQUE KEY uq_consulta_paciente (id,mascota_id);

CREATE TABLE jaula (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  codigo VARCHAR(80) NOT NULL UNIQUE,
  descripcion VARCHAR(255) NOT NULL,
  activa BOOLEAN NOT NULL DEFAULT TRUE,
  creado_por BIGINT UNSIGNED NOT NULL,
  actualizado_por BIGINT UNSIGNED NOT NULL,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  FOREIGN KEY(creado_por) REFERENCES usuario(id),
  FOREIGN KEY(actualizado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE hospitalizacion (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  consulta_id BIGINT UNSIGNED NOT NULL,
  mascota_id BIGINT UNSIGNED NOT NULL,
  veterinario_id BIGINT UNSIGNED NOT NULL,
  motivo TEXT NOT NULL,
  ingresado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  alta_en DATETIME(6) NULL,
  creado_por BIGINT UNSIGNED NOT NULL,
  paciente_activo BIGINT UNSIGNED GENERATED ALWAYS AS (IF(alta_en IS NULL,mascota_id,NULL)) STORED,
  UNIQUE KEY uq_hospitalizacion_paciente_activo (paciente_activo),
  KEY ix_hospitalizacion_historial (mascota_id,ingresado_en,id),
  FOREIGN KEY(consulta_id,mascota_id) REFERENCES consulta(id,mascota_id),
  FOREIGN KEY(veterinario_id) REFERENCES veterinario(id),
  FOREIGN KEY(creado_por) REFERENCES usuario(id),
  CHECK(alta_en IS NULL OR alta_en>=ingresado_en)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE hospitalizacion_estancia (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  hospitalizacion_id BIGINT UNSIGNED NOT NULL,
  jaula_id BIGINT UNSIGNED NOT NULL,
  inicio DATETIME(6) NOT NULL,
  fin DATETIME(6) NULL,
  creado_por BIGINT UNSIGNED NOT NULL,
  jaula_ocupada BIGINT UNSIGNED GENERATED ALWAYS AS (IF(fin IS NULL,jaula_id,NULL)) STORED,
  hospitalizacion_actual BIGINT UNSIGNED GENERATED ALWAYS AS (IF(fin IS NULL,hospitalizacion_id,NULL)) STORED,
  UNIQUE KEY uq_jaula_ocupada (jaula_ocupada),
  UNIQUE KEY uq_estancia_actual (hospitalizacion_actual),
  KEY ix_estancia_historial (hospitalizacion_id,inicio,id),
  FOREIGN KEY(hospitalizacion_id) REFERENCES hospitalizacion(id),
  FOREIGN KEY(jaula_id) REFERENCES jaula(id),
  FOREIGN KEY(creado_por) REFERENCES usuario(id),
  CHECK(fin IS NULL OR fin>=inicio)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE hospitalizacion_monitorizacion (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  hospitalizacion_id BIGINT UNSIGNED NOT NULL,
  ocurrido_en DATETIME(6) NOT NULL,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NOT NULL,
  peso DECIMAL(8,3) NULL CHECK(peso>0),
  temperatura DECIMAL(5,2) NULL CHECK(temperatura>0),
  frecuencia_cardiaca INT NULL CHECK(frecuencia_cardiaca>0),
  frecuencia_respiratoria INT NULL CHECK(frecuencia_respiratoria>0),
  observaciones TEXT NOT NULL,
  KEY ix_monitorizacion_historial(hospitalizacion_id,ocurrido_en,id),
  FOREIGN KEY(hospitalizacion_id) REFERENCES hospitalizacion(id),
  FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE hospitalizacion_alimentacion (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  hospitalizacion_id BIGINT UNSIGNED NOT NULL,
  ocurrido_en DATETIME(6) NOT NULL,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NOT NULL,
  alimento VARCHAR(255) NOT NULL,
  cantidad DECIMAL(18,6) NOT NULL CHECK(cantidad>=0),
  unidad VARCHAR(80) NOT NULL,
  tolerancia VARCHAR(255) NOT NULL,
  observaciones TEXT NULL,
  KEY ix_alimentacion_historial(hospitalizacion_id,ocurrido_en,id),
  FOREIGN KEY(hospitalizacion_id) REFERENCES hospitalizacion(id),
  FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE hospitalizacion_medicacion (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  hospitalizacion_id BIGINT UNSIGNED NOT NULL,
  indicacion_id BIGINT UNSIGNED NOT NULL,
  ocurrido_en DATETIME(6) NOT NULL,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NOT NULL,
  medicamento VARCHAR(255) NOT NULL,
  dosis DECIMAL(18,6) NOT NULL CHECK(dosis>0),
  unidad VARCHAR(80) NOT NULL,
  via VARCHAR(80) NOT NULL,
  observaciones TEXT NULL,
  KEY ix_medicacion_historial(hospitalizacion_id,ocurrido_en,id),
  FOREIGN KEY(hospitalizacion_id) REFERENCES hospitalizacion(id),
  FOREIGN KEY(indicacion_id) REFERENCES receta_indicacion(id),
  FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE hospitalizacion_alta (
  hospitalizacion_id BIGINT UNSIGNED PRIMARY KEY,
  veterinario_id BIGINT UNSIGNED NOT NULL,
  creado_por BIGINT UNSIGNED NOT NULL,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  condicion VARCHAR(160) NOT NULL,
  resumen TEXT NOT NULL,
  indicaciones TEXT NOT NULL,
  seguimiento DATE NULL,
  FOREIGN KEY(hospitalizacion_id) REFERENCES hospitalizacion(id),
  FOREIGN KEY(veterinario_id) REFERENCES veterinario(id),
  FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO permiso(codigo) VALUES ('HOSPITALIZATION_READ'),('HOSPITALIZATION_WRITE'),('HOSPITALIZATION_CARE'),('HOSPITALIZATION_CONFIG')
ON DUPLICATE KEY UPDATE codigo=permiso.codigo;
INSERT INTO rol_permiso(rol_id,permiso_id)
SELECT r.id,p.id FROM rol r CROSS JOIN permiso p
WHERE ((r.codigo='VETERINARIAN' AND p.codigo IN ('HOSPITALIZATION_READ','HOSPITALIZATION_WRITE','HOSPITALIZATION_CARE'))
 OR (r.codigo='ASSISTANT' AND p.codigo IN ('HOSPITALIZATION_READ','HOSPITALIZATION_CARE'))
 OR (r.codigo='ADMIN' AND p.codigo='HOSPITALIZATION_CONFIG'))
AND NOT EXISTS(SELECT 1 FROM rol_permiso rp WHERE rp.rol_id=r.id AND rp.permiso_id=p.id);
