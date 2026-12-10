ALTER TABLE cita MODIFY estado VARCHAR(20) NOT NULL;
UPDATE cita SET estado = CASE estado
  WHEN 'PROGRAMADA' THEN 'PENDING' WHEN 'CONFIRMADA' THEN 'CONFIRMED'
  WHEN 'LLEGO' THEN 'CHECKED_IN' WHEN 'ATENDIDA' THEN 'COMPLETED'
  WHEN 'CANCELADA' THEN 'CANCELLED' WHEN 'INASISTENCIA' THEN 'NO_SHOW' ELSE estado END;
ALTER TABLE cita
  ADD CONSTRAINT ck_cita_estado CHECK (estado IN
    ('PENDING','CONFIRMED','CHECKED_IN','IN_PROGRESS','COMPLETED','CANCELLED','NO_SHOW')),
  ADD propietario_id BIGINT UNSIGNED NULL,
  ADD CONSTRAINT fk_cita_propietario FOREIGN KEY (propietario_id) REFERENCES propietario(id);

UPDATE cita c SET propietario_id = (
  SELECT h.propietario_id FROM responsabilidad h WHERE h.mascota_id = c.mascota_id
    AND h.desde <= c.creado_en AND (h.hasta IS NULL OR h.hasta > c.creado_en)
  ORDER BY h.desde DESC, h.id DESC LIMIT 1
);

CREATE TABLE horario_veterinario (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  veterinario_id BIGINT UNSIGNED NOT NULL,
  dia TINYINT UNSIGNED NOT NULL,
  inicio TIME NOT NULL,
  fin TIME NOT NULL,
  PRIMARY KEY (id),
  KEY ix_horario_veterinario_1 (veterinario_id,dia),
  CONSTRAINT ck_horario_veterinario_2 CHECK (dia BETWEEN 1 AND 7 AND fin > inicio),
  CONSTRAINT fk_horario_veterinario_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_horario_veterinario_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_horario_veterinario_3 FOREIGN KEY (veterinario_id) REFERENCES veterinario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE bloqueo_agenda (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  veterinario_id BIGINT UNSIGNED NOT NULL,
  inicio DATETIME(6) NOT NULL,
  fin DATETIME(6) NOT NULL,
  motivo VARCHAR(255) NOT NULL,
  PRIMARY KEY (id),
  KEY ix_bloqueo_agenda_1 (veterinario_id,inicio),
  CONSTRAINT ck_bloqueo_agenda_2 CHECK (fin > inicio),
  CONSTRAINT fk_bloqueo_agenda_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_bloqueo_agenda_2 FOREIGN KEY (veterinario_id) REFERENCES veterinario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE cita_evento (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  cita_id BIGINT UNSIGNED NOT NULL,
  tipo VARCHAR(80) NOT NULL,
  antes JSON NULL,
  despues JSON NOT NULL,
  motivo VARCHAR(255) NULL,
  PRIMARY KEY (id),
  KEY ix_cita_evento_1 (cita_id,creado_en),
  CONSTRAINT fk_cita_evento_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_cita_evento_2 FOREIGN KEY (cita_id) REFERENCES cita (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO permiso (codigo) VALUES ('AGENDA_READ'), ('AGENDA_WRITE'), ('AGENDA_CONFIG')
ON DUPLICATE KEY UPDATE codigo = permiso.codigo;
INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM rol r CROSS JOIN permiso p
WHERE ((r.codigo IN ('RECEPTIONIST','VETERINARIAN','ASSISTANT') AND p.codigo = 'AGENDA_READ')
    OR (r.codigo = 'RECEPTIONIST' AND p.codigo = 'AGENDA_WRITE')
    OR (r.codigo = 'ADMIN' AND p.codigo = 'AGENDA_CONFIG'))
AND NOT EXISTS (SELECT 1 FROM rol_permiso rp WHERE rp.rol_id = r.id AND rp.permiso_id = p.id);
