ALTER TABLE consulta ADD COLUMN diagnostico_diferencial TEXT NULL,
  ADD COLUMN pronostico TEXT NULL, ADD COLUMN signos JSON NULL,
  ADD COLUMN peso_registrado_en DATETIME(6) NULL,
  ADD COLUMN peso_registrado_por BIGINT UNSIGNED NULL,
  ADD FOREIGN KEY (peso_registrado_por) REFERENCES usuario(id),
  ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

CREATE TABLE diagnostico_catalogo (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  codigo VARCHAR(40) NOT NULL UNIQUE,
  nombre VARCHAR(160) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO diagnostico_catalogo (codigo,nombre) VALUES
 ('DERMATITIS','Dermatitis'), ('OTITIS','Otitis'), ('GASTROENTERITIS','Gastroenteritis');

CREATE TABLE diagnostico (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  consulta_id BIGINT UNSIGNED NOT NULL,
  catalogo_id BIGINT UNSIGNED NOT NULL,
  certeza VARCHAR(12) NOT NULL CHECK (certeza IN ('SUSPECTED','CONFIRMED')),
  UNIQUE KEY uq_diagnostico_consulta (consulta_id,catalogo_id),
  FOREIGN KEY (consulta_id) REFERENCES consulta(id),
  FOREIGN KEY (catalogo_id) REFERENCES diagnostico_catalogo(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE signo_catalogo (
  codigo VARCHAR(40) PRIMARY KEY,
  nombre VARCHAR(100) NOT NULL,
  unidad VARCHAR(30) NOT NULL,
  minimo DECIMAL(12,3) NOT NULL,
  maximo DECIMAL(12,3) NOT NULL,
  CHECK (minimo < maximo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE consulta_enmienda (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  consulta_id BIGINT UNSIGNED NOT NULL,
  veterinario_id BIGINT UNSIGNED NOT NULL,
  motivo VARCHAR(255) NOT NULL,
  contenido TEXT NOT NULL,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  KEY ix_enmienda_consulta (consulta_id, id),
  FOREIGN KEY (consulta_id) REFERENCES consulta(id),
  FOREIGN KEY (veterinario_id) REFERENCES veterinario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO permiso (codigo) VALUES ('CONSULTATION_WRITE'),('CONSULTATION_MEASURE'),('CONSULTATION_CONFIG')
ON DUPLICATE KEY UPDATE codigo=permiso.codigo;
INSERT INTO rol_permiso (rol_id,permiso_id)
SELECT r.id,p.id FROM rol r CROSS JOIN permiso p
WHERE ((r.codigo='VETERINARIAN' AND p.codigo='CONSULTATION_WRITE')
    OR (r.codigo='ASSISTANT' AND p.codigo='CONSULTATION_MEASURE')
    OR (r.codigo='ADMIN' AND p.codigo='CONSULTATION_CONFIG'))
AND NOT EXISTS (SELECT 1 FROM rol_permiso rp WHERE rp.rol_id=r.id AND rp.permiso_id=p.id);
