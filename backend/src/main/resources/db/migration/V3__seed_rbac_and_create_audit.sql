INSERT INTO rol (codigo) VALUES ('ADMIN'), ('VETERINARIAN'), ('RECEPTIONIST'), ('ASSISTANT'), ('PHARMACIST'), ('CASHIER')
ON DUPLICATE KEY UPDATE codigo = rol.codigo;

INSERT INTO permiso (codigo) VALUES
  ('USERS_READ'),
  ('USERS_WRITE'),
  ('USERS_ASSIGN'),
  ('ROLES_READ'),
  ('ROLES_WRITE'),
  ('ROLES_ASSIGN'),
  ('PERMISSIONS_READ'),
  ('PERMISSIONS_WRITE'),
  ('AUDIT_READ')
ON DUPLICATE KEY UPDATE codigo = permiso.codigo;

INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM rol r CROSS JOIN permiso p
WHERE r.codigo = 'ADMIN' AND p.codigo IN ('USERS_READ', 'USERS_WRITE', 'USERS_ASSIGN', 'ROLES_READ', 'ROLES_WRITE', 'ROLES_ASSIGN', 'PERMISSIONS_READ', 'PERMISSIONS_WRITE', 'AUDIT_READ')
AND NOT EXISTS (SELECT 1 FROM rol_permiso rp WHERE rp.rol_id = r.id AND rp.permiso_id = p.id);

CREATE TABLE auditoria_evento (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  actor_id BIGINT UNSIGNED NULL,
  accion VARCHAR(80) NOT NULL,
  entidad_tipo VARCHAR(80) NOT NULL,
  entidad_id BIGINT UNSIGNED NOT NULL,
  resultado VARCHAR(80) NOT NULL DEFAULT 'CONFIRMADO',
  trace_id VARCHAR(80) NULL,
  metadatos JSON NOT NULL,
  KEY ix_auditoria_objetivo (entidad_tipo, entidad_id, creado_en),
  KEY ix_auditoria_actor (actor_id, creado_en),
  CONSTRAINT fk_auditoria_actor FOREIGN KEY (actor_id) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
