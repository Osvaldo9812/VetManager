-- Cuenta personal y guardia de caja
CREATE TABLE usuario (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  login VARCHAR(80) NOT NULL,
  nombre VARCHAR(255) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  desactivado_en DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_usuario_1 (login),
  CONSTRAINT fk_usuario_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_usuario_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Perfil predefinido
CREATE TABLE rol (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  codigo VARCHAR(80) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_rol_1 (codigo),
  CONSTRAINT fk_rol_1 FOREIGN KEY (creado_por) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Acción autorizable
CREATE TABLE permiso (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  codigo VARCHAR(80) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_permiso_1 (codigo),
  CONSTRAINT fk_permiso_1 FOREIGN KEY (creado_por) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Asignación de perfiles
CREATE TABLE usuario_rol (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  usuario_id BIGINT UNSIGNED NOT NULL,
  rol_id BIGINT UNSIGNED NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_usuario_rol_1 (usuario_id,rol_id),
  CONSTRAINT fk_usuario_rol_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_usuario_rol_2 FOREIGN KEY (usuario_id) REFERENCES usuario (id),
  CONSTRAINT fk_usuario_rol_3 FOREIGN KEY (rol_id) REFERENCES rol (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Permisos de cada perfil
CREATE TABLE rol_permiso (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  rol_id BIGINT UNSIGNED NOT NULL,
  permiso_id BIGINT UNSIGNED NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_rol_permiso_1 (rol_id,permiso_id),
  CONSTRAINT fk_rol_permiso_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_rol_permiso_2 FOREIGN KEY (rol_id) REFERENCES rol (id),
  CONSTRAINT fk_rol_permiso_3 FOREIGN KEY (permiso_id) REFERENCES permiso (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
