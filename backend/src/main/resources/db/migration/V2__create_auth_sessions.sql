CREATE TABLE sesion (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  usuario_id BIGINT UNSIGNED NOT NULL,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  expira_en DATETIME(6) NOT NULL,
  revocada_en DATETIME(6) NULL,
  PRIMARY KEY (id),
  KEY ix_sesion_usuario (usuario_id, revocada_en),
  CONSTRAINT fk_sesion_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE token_renovacion (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  sesion_id BIGINT UNSIGNED NOT NULL,
  huella BINARY(32) NOT NULL,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  expira_en DATETIME(6) NOT NULL,
  consumido_en DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_token_renovacion_huella (huella),
  CONSTRAINT fk_token_sesion FOREIGN KEY (sesion_id) REFERENCES sesion (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
