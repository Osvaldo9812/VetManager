CREATE TABLE expediente_historia (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  expediente_id BIGINT UNSIGNED NOT NULL,
  veterinario_id BIGINT UNSIGNED NOT NULL,
  tipo VARCHAR(20) NOT NULL,
  titulo VARCHAR(120) NOT NULL,
  contenido TEXT NOT NULL,
  ocurrido_en DATETIME(6) NOT NULL,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  corrige_id BIGINT UNSIGNED NULL UNIQUE,
  motivo_correccion VARCHAR(255) NULL,
  UNIQUE KEY uq_historia_expediente (expediente_id, id),
  KEY ix_historia_cronologia (expediente_id, ocurrido_en, id),
  FOREIGN KEY (expediente_id) REFERENCES expediente(id),
  FOREIGN KEY (veterinario_id) REFERENCES veterinario(id),
  FOREIGN KEY (expediente_id, corrige_id) REFERENCES expediente_historia(expediente_id, id),
  CHECK ((corrige_id IS NULL) = (motivo_correccion IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE expediente_adjunto (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  expediente_id BIGINT UNSIGNED NOT NULL,
  veterinario_id BIGINT UNSIGNED NOT NULL,
  nombre VARCHAR(120) NOT NULL,
  tipo VARCHAR(32) NOT NULL,
  datos MEDIUMBLOB NOT NULL,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  KEY ix_adjunto_expediente (expediente_id, id),
  FOREIGN KEY (expediente_id) REFERENCES expediente(id),
  FOREIGN KEY (veterinario_id) REFERENCES veterinario(id),
  CHECK (OCTET_LENGTH(datos) BETWEEN 1 AND 2097152)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO permiso (codigo) VALUES ('MEDICAL_READ'), ('MEDICAL_WRITE')
ON DUPLICATE KEY UPDATE codigo = permiso.codigo;

INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM rol r JOIN permiso p ON p.codigo IN ('MEDICAL_READ','MEDICAL_WRITE')
WHERE r.codigo = 'VETERINARIAN'
AND NOT EXISTS (SELECT 1 FROM rol_permiso rp WHERE rp.rol_id = r.id AND rp.permiso_id = p.id);
