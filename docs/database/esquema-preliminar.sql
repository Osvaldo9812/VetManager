-- Borrador MySQL 8.0.16+ · ejecutar exclusivamente en un esquema vacío de revisión tras autorización. Las tablas FUTURO de compras y fiscalidad son exploratorias. Usar sesión UTC. Sin DROP, CREATE DATABASE ni datos iniciales.
SET SESSION time_zone = '+00:00';

-- Configuración de sede
CREATE TABLE clinica (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  nombre VARCHAR(255) NOT NULL,
  zona_horaria VARCHAR(80) NOT NULL,
  moneda CHAR(3) NOT NULL,
  activo BOOLEAN NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT fk_clinica_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_clinica_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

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

-- Sesión revocable de cuenta
CREATE TABLE sesion (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  usuario_id BIGINT UNSIGNED NOT NULL,
  expira_en DATETIME(6) NOT NULL,
  revocada_en DATETIME(6) NULL,
  PRIMARY KEY (id),
  KEY ix_sesion_1 (usuario_id,revocada_en),
  CONSTRAINT fk_sesion_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_sesion_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_sesion_3 FOREIGN KEY (usuario_id) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Huella y rotación de renovación
CREATE TABLE token_renovacion (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  sesion_id BIGINT UNSIGNED NOT NULL,
  huella BINARY(32) NOT NULL,
  expira_en DATETIME(6) NOT NULL,
  consumido_en DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_token_renovacion_1 (huella),
  CONSTRAINT fk_token_renovacion_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_token_renovacion_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_token_renovacion_3 FOREIGN KEY (sesion_id) REFERENCES sesion (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Perfil profesional y guardia de agenda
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

-- Contacto responsable
CREATE TABLE propietario (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  nombre VARCHAR(255) NOT NULL,
  telefono VARCHAR(80) NULL,
  correo VARCHAR(255) NULL,
  archivado_en DATETIME(6) NULL,
  PRIMARY KEY (id),
  KEY ix_propietario_1 (telefono),
  KEY ix_propietario_2 (nombre),
  CONSTRAINT fk_propietario_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_propietario_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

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

-- Identidad del expediente longitudinal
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

-- Disponibilidad semanal en hora local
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

-- Excepción a disponibilidad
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

-- Reserva por profesional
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

-- Cambios de franja y estado con evidencia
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

-- Episodio clínico con cita opcional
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

-- Asignación de personal a episodio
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

-- Captura clínica con unidad
CREATE TABLE medicion (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  consulta_id BIGINT UNSIGNED NOT NULL,
  tipo VARCHAR(80) NOT NULL,
  valor DECIMAL(18,6) NOT NULL,
  unidad VARCHAR(80) NOT NULL,
  medido_en DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY ix_medicion_1 (consulta_id,medido_en),
  CONSTRAINT fk_medicion_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_medicion_2 FOREIGN KEY (consulta_id) REFERENCES consulta (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Evaluación diagnóstica del episodio
CREATE TABLE diagnostico (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  consulta_id BIGINT UNSIGNED NOT NULL,
  descripcion TEXT NOT NULL,
  certeza ENUM('PRESUNTIVO', 'CONFIRMADO') NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT fk_diagnostico_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_diagnostico_2 FOREIGN KEY (consulta_id) REFERENCES consulta (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Corrección aditiva de consulta
CREATE TABLE enmienda (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  consulta_id BIGINT UNSIGNED NOT NULL,
  motivo VARCHAR(255) NOT NULL,
  contenido TEXT NOT NULL,
  PRIMARY KEY (id),
  KEY ix_enmienda_1 (consulta_id,creado_en),
  CONSTRAINT fk_enmienda_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_enmienda_2 FOREIGN KEY (consulta_id) REFERENCES consulta (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Catálogo y umbral en unidad base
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

-- Concepto cobrable sin inventario
CREATE TABLE servicio (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  codigo VARCHAR(80) NOT NULL,
  nombre VARCHAR(255) NOT NULL,
  precio DECIMAL(18,4) NOT NULL,
  archivado_en DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_servicio_1 (codigo),
  CONSTRAINT ck_servicio_2 CHECK (precio >= 0),
  CONSTRAINT fk_servicio_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_servicio_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Identidad de lote propio, externo o saldo sin lote comercial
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

-- Proyección transaccional de existencias
CREATE TABLE saldo_lote (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  lote_id BIGINT UNSIGNED NOT NULL,
  cantidad DECIMAL(18,6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_saldo_lote_1 (lote_id),
  CONSTRAINT ck_saldo_lote_2 CHECK (cantidad >= 0),
  CONSTRAINT fk_saldo_lote_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_saldo_lote_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_saldo_lote_3 FOREIGN KEY (lote_id) REFERENCES lote (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Vacuna o desparasitación y seguimiento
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

-- Identidad de prescripción por episodio
CREATE TABLE receta (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  consulta_id BIGINT UNSIGNED NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT fk_receta_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_receta_2 FOREIGN KEY (consulta_id) REFERENCES consulta (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Instantánea emitida por prescriptor
CREATE TABLE receta_version (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  receta_id BIGINT UNSIGNED NOT NULL,
  numero INT UNSIGNED NOT NULL,
  veterinario_id BIGINT UNSIGNED NOT NULL,
  emitido_en DATETIME(6) NOT NULL,
  motivo_cambio VARCHAR(255) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_receta_version_1 (receta_id,numero),
  CONSTRAINT ck_receta_version_2 CHECK (numero > 0),
  CONSTRAINT fk_receta_version_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_receta_version_2 FOREIGN KEY (receta_id) REFERENCES receta (id),
  CONSTRAINT fk_receta_version_3 FOREIGN KEY (veterinario_id) REFERENCES veterinario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Medicamento e instrucciones de versión
CREATE TABLE receta_indicacion (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  version_id BIGINT UNSIGNED NOT NULL,
  producto_id BIGINT UNSIGNED NULL,
  medicamento VARCHAR(255) NOT NULL,
  dosis DECIMAL(18,6) NOT NULL,
  unidad VARCHAR(80) NOT NULL,
  via VARCHAR(80) NOT NULL,
  frecuencia VARCHAR(255) NOT NULL,
  duracion_instruccion VARCHAR(255) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ck_receta_indicacion_1 CHECK (dosis > 0),
  CONSTRAINT fk_receta_indicacion_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_receta_indicacion_2 FOREIGN KEY (version_id) REFERENCES receta_version (id),
  CONSTRAINT fk_receta_indicacion_3 FOREIGN KEY (producto_id) REFERENCES producto (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Cabecera de transacción comercial
CREATE TABLE venta (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  folio VARCHAR(80) NOT NULL,
  pagador_id BIGINT UNSIGNED NULL,
  estado ENUM('PENDIENTE', 'CONFIRMADA', 'REVERSADA') NOT NULL,
  moneda CHAR(3) NOT NULL,
  confirmado_en DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_venta_1 (folio),
  KEY ix_venta_2 (estado,confirmado_en),
  CONSTRAINT fk_venta_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_venta_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_venta_3 FOREIGN KEY (pagador_id) REFERENCES propietario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Producto o servicio y precio histórico
CREATE TABLE venta_linea (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  venta_id BIGINT UNSIGNED NOT NULL,
  producto_id BIGINT UNSIGNED NULL,
  servicio_id BIGINT UNSIGNED NULL,
  descripcion VARCHAR(255) NOT NULL,
  cantidad DECIMAL(18,6) NOT NULL,
  precio_unitario DECIMAL(18,4) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_venta_linea_1 (id,producto_id),
  CONSTRAINT ck_venta_linea_2 CHECK ((producto_id IS NULL) <> (servicio_id IS NULL)),
  CONSTRAINT ck_venta_linea_3 CHECK (cantidad > 0 AND precio_unitario >= 0),
  CONSTRAINT fk_venta_linea_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_venta_linea_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_venta_linea_3 FOREIGN KEY (venta_id) REFERENCES venta (id),
  CONSTRAINT fk_venta_linea_4 FOREIGN KEY (producto_id) REFERENCES producto (id),
  CONSTRAINT fk_venta_linea_5 FOREIGN KEY (servicio_id) REFERENCES servicio (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Asignación de producto vendido a lote e indicación
CREATE TABLE dispensacion (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  linea_id BIGINT UNSIGNED NOT NULL,
  producto_id BIGINT UNSIGNED NOT NULL,
  lote_id BIGINT UNSIGNED NOT NULL,
  indicacion_id BIGINT UNSIGNED NULL,
  cantidad DECIMAL(18,6) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ck_dispensacion_1 CHECK (cantidad > 0),
  CONSTRAINT fk_dispensacion_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_dispensacion_2 FOREIGN KEY (indicacion_id) REFERENCES receta_indicacion (id),
  CONSTRAINT fk_dispensacion_3 FOREIGN KEY (linea_id, producto_id) REFERENCES venta_linea (id, producto_id),
  CONSTRAINT fk_dispensacion_4 FOREIGN KEY (lote_id, producto_id) REFERENCES lote (id, producto_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Apertura y arqueo de cajero
CREATE TABLE turno (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  cajero_id BIGINT UNSIGNED NOT NULL,
  moneda CHAR(3) NOT NULL,
  fondo DECIMAL(18,4) NOT NULL,
  cerrado_en DATETIME(6) NULL,
  esperado_cierre DECIMAL(18,4) NULL,
  contado DECIMAL(18,4) NULL,
  motivo_diferencia VARCHAR(255) NULL,
  abierto BIGINT UNSIGNED GENERATED ALWAYS AS (IF(cerrado_en IS NULL, cajero_id, NULL)) STORED,
  PRIMARY KEY (id),
  UNIQUE KEY uq_turno_1 (abierto),
  KEY ix_turno_2 (cajero_id,creado_en),
  CONSTRAINT ck_turno_3 CHECK (fondo >= 0 AND (cerrado_en IS NULL OR (contado IS NOT NULL AND contado >= 0 AND esperado_cierre IS NOT NULL AND (contado = esperado_cierre OR motivo_diferencia IS NOT NULL)))),
  CONSTRAINT fk_turno_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_turno_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_turno_3 FOREIGN KEY (cajero_id) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Liquidación íntegra de la venta
CREATE TABLE pago (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  venta_id BIGINT UNSIGNED NOT NULL,
  turno_id BIGINT UNSIGNED NOT NULL,
  metodo ENUM('EFECTIVO', 'TARJETA', 'TRANSFERENCIA', 'OTRO') NOT NULL,
  importe DECIMAL(18,4) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_pago_1 (venta_id),
  KEY ix_pago_2 (turno_id,creado_en),
  CONSTRAINT ck_pago_3 CHECK (importe >= 0),
  CONSTRAINT fk_pago_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_pago_2 FOREIGN KEY (venta_id) REFERENCES venta (id),
  CONSTRAINT fk_pago_3 FOREIGN KEY (turno_id) REFERENCES turno (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Recibo interno de pago
CREATE TABLE comprobante (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  pago_id BIGINT UNSIGNED NOT NULL,
  folio VARCHAR(80) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_comprobante_1 (pago_id),
  UNIQUE KEY uq_comprobante_2 (folio),
  CONSTRAINT fk_comprobante_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_comprobante_2 FOREIGN KEY (pago_id) REFERENCES pago (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Reembolso total autorizado de pago
CREATE TABLE reversa (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  pago_id BIGINT UNSIGNED NOT NULL,
  turno_id BIGINT UNSIGNED NOT NULL,
  autorizado_por BIGINT UNSIGNED NOT NULL,
  autorizado_en DATETIME(6) NOT NULL,
  motivo VARCHAR(255) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_reversa_1 (pago_id),
  KEY ix_reversa_2 (turno_id,creado_en),
  CONSTRAINT fk_reversa_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_reversa_2 FOREIGN KEY (pago_id) REFERENCES pago (id),
  CONSTRAINT fk_reversa_3 FOREIGN KEY (turno_id) REFERENCES turno (id),
  CONSTRAINT fk_reversa_4 FOREIGN KEY (autorizado_por) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Retorno físico vinculado a dispensación original
CREATE TABLE devolucion (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  reversa_id BIGINT UNSIGNED NOT NULL,
  dispensacion_id BIGINT UNSIGNED NOT NULL,
  cantidad DECIMAL(18,6) NOT NULL,
  reincorporable BOOLEAN NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_devolucion_1 (reversa_id,dispensacion_id),
  CONSTRAINT ck_devolucion_2 CHECK (cantidad > 0),
  CONSTRAINT fk_devolucion_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_devolucion_2 FOREIGN KEY (reversa_id) REFERENCES reversa (id),
  CONSTRAINT fk_devolucion_3 FOREIGN KEY (dispensacion_id) REFERENCES dispensacion (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Intento comercial y resultado recuperable
CREATE TABLE idempotencia (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actor_id BIGINT UNSIGNED NOT NULL,
  operacion VARCHAR(80) NOT NULL,
  clave VARBINARY(128) NOT NULL,
  huella BINARY(32) NOT NULL,
  pago_id BIGINT UNSIGNED NULL,
  expira_en DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_idempotencia_1 (actor_id,operacion,clave),
  KEY ix_idempotencia_2 (expira_en),
  CONSTRAINT fk_idempotencia_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_idempotencia_2 FOREIGN KEY (actor_id) REFERENCES usuario (id),
  CONSTRAINT fk_idempotencia_3 FOREIGN KEY (pago_id) REFERENCES pago (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- FUTURO Contacto de abastecimiento
CREATE TABLE proveedor (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  codigo VARCHAR(80) NOT NULL,
  nombre VARCHAR(255) NOT NULL,
  contacto VARCHAR(255) NULL,
  archivado_en DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_proveedor_1 (codigo),
  CONSTRAINT fk_proveedor_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_proveedor_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- FUTURO Orden a proveedor
CREATE TABLE orden_compra (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  proveedor_id BIGINT UNSIGNED NOT NULL,
  folio VARCHAR(80) NOT NULL,
  estado VARCHAR(80) NOT NULL,
  moneda CHAR(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_orden_compra_1 (folio),
  KEY ix_orden_compra_2 (proveedor_id,creado_en),
  CONSTRAINT fk_orden_compra_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_orden_compra_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_orden_compra_3 FOREIGN KEY (proveedor_id) REFERENCES proveedor (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- FUTURO Producto y condiciones de compra
CREATE TABLE orden_compra_linea (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  orden_id BIGINT UNSIGNED NOT NULL,
  producto_id BIGINT UNSIGNED NOT NULL,
  cantidad DECIMAL(18,6) NOT NULL,
  costo DECIMAL(18,4) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT ck_orden_compra_linea_1 CHECK (cantidad > 0 AND costo >= 0),
  CONSTRAINT fk_orden_compra_linea_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_orden_compra_linea_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_orden_compra_linea_3 FOREIGN KEY (orden_id) REFERENCES orden_compra (id),
  CONSTRAINT fk_orden_compra_linea_4 FOREIGN KEY (producto_id) REFERENCES producto (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- FUTURO Recepción parcial de una orden
CREATE TABLE recepcion_compra (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  orden_id BIGINT UNSIGNED NOT NULL,
  folio VARCHAR(80) NOT NULL,
  recibido_en DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_recepcion_compra_1 (folio),
  CONSTRAINT fk_recepcion_compra_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_recepcion_compra_2 FOREIGN KEY (orden_id) REFERENCES orden_compra (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- FUTURO Asignación recibida por lote
CREATE TABLE recepcion_compra_linea (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  recepcion_id BIGINT UNSIGNED NOT NULL,
  orden_linea_id BIGINT UNSIGNED NOT NULL,
  lote_id BIGINT UNSIGNED NOT NULL,
  cantidad DECIMAL(18,6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_recepcion_compra_linea_1 (recepcion_id,orden_linea_id,lote_id),
  CONSTRAINT ck_recepcion_compra_linea_2 CHECK (cantidad > 0),
  CONSTRAINT fk_recepcion_compra_linea_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_recepcion_compra_linea_2 FOREIGN KEY (recepcion_id) REFERENCES recepcion_compra (id),
  CONSTRAINT fk_recepcion_compra_linea_3 FOREIGN KEY (orden_linea_id) REFERENCES orden_compra_linea (id),
  CONSTRAINT fk_recepcion_compra_linea_4 FOREIGN KEY (lote_id) REFERENCES lote (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Libro de movimientos y origen verificable
CREATE TABLE movimiento_stock (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  lote_id BIGINT UNSIGNED NOT NULL,
  tipo ENUM('ENTRADA', 'AJUSTE', 'APLICACION', 'VENTA', 'DEVOLUCION') NOT NULL,
  delta DECIMAL(18,6) NOT NULL,
  motivo VARCHAR(255) NULL,
  aplicacion_id BIGINT UNSIGNED NULL,
  dispensacion_id BIGINT UNSIGNED NULL,
  devolucion_id BIGINT UNSIGNED NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_movimiento_stock_1 (aplicacion_id),
  UNIQUE KEY uq_movimiento_stock_2 (dispensacion_id),
  UNIQUE KEY uq_movimiento_stock_3 (devolucion_id),
  KEY ix_movimiento_stock_4 (lote_id,creado_en),
  CONSTRAINT ck_movimiento_stock_5 CHECK ((tipo = 'ENTRADA' AND delta > 0 AND motivo IS NOT NULL AND aplicacion_id IS NULL AND dispensacion_id IS NULL AND devolucion_id IS NULL) OR (tipo = 'AJUSTE' AND delta <> 0 AND motivo IS NOT NULL AND aplicacion_id IS NULL AND dispensacion_id IS NULL AND devolucion_id IS NULL) OR (tipo = 'APLICACION' AND delta < 0 AND aplicacion_id IS NOT NULL AND dispensacion_id IS NULL AND devolucion_id IS NULL) OR (tipo = 'VENTA' AND delta < 0 AND aplicacion_id IS NULL AND dispensacion_id IS NOT NULL AND devolucion_id IS NULL) OR (tipo = 'DEVOLUCION' AND delta > 0 AND aplicacion_id IS NULL AND dispensacion_id IS NULL AND devolucion_id IS NOT NULL)),
  CONSTRAINT fk_movimiento_stock_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_movimiento_stock_2 FOREIGN KEY (lote_id) REFERENCES lote (id),
  CONSTRAINT fk_movimiento_stock_3 FOREIGN KEY (aplicacion_id) REFERENCES aplicacion (id),
  CONSTRAINT fk_movimiento_stock_4 FOREIGN KEY (dispensacion_id) REFERENCES dispensacion (id),
  CONSTRAINT fk_movimiento_stock_5 FOREIGN KEY (devolucion_id) REFERENCES devolucion (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- FUTURO Documento fiscal separado del recibo
CREATE TABLE factura (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  actualizado_por BIGINT UNSIGNED NULL,
  venta_id BIGINT UNSIGNED NOT NULL,
  referencia_interna VARCHAR(80) NOT NULL,
  identificador_fiscal VARCHAR(255) NULL,
  estado VARCHAR(80) NOT NULL,
  emitido_en DATETIME(6) NULL,
  receptor_snapshot JSON NULL,
  importe DECIMAL(18,4) NOT NULL,
  moneda CHAR(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_factura_1 (referencia_interna),
  UNIQUE KEY uq_factura_2 (identificador_fiscal),
  CONSTRAINT ck_factura_3 CHECK (importe >= 0),
  CONSTRAINT fk_factura_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_factura_2 FOREIGN KEY (actualizado_por) REFERENCES usuario (id),
  CONSTRAINT fk_factura_3 FOREIGN KEY (venta_id) REFERENCES venta (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- FUTURO Intentos y cambios de estado fiscal
CREATE TABLE factura_evento (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  creado_por BIGINT UNSIGNED NULL,
  factura_id BIGINT UNSIGNED NOT NULL,
  tipo VARCHAR(80) NOT NULL,
  referencia VARCHAR(255) NULL,
  motivo VARCHAR(255) NULL,
  PRIMARY KEY (id),
  KEY ix_factura_evento_1 (factura_id,creado_en),
  CONSTRAINT fk_factura_evento_1 FOREIGN KEY (creado_por) REFERENCES usuario (id),
  CONSTRAINT fk_factura_evento_2 FOREIGN KEY (factura_id) REFERENCES factura (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Rastro transversal con objetivo tipado
CREATE TABLE auditoria_evento (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  actor_id BIGINT UNSIGNED NULL,
  accion VARCHAR(80) NOT NULL,
  entidad_tipo VARCHAR(80) NOT NULL,
  entidad_id BIGINT UNSIGNED NULL,
  resultado VARCHAR(80) NOT NULL,
  trace_id VARCHAR(80) NOT NULL,
  metadatos JSON NULL,
  PRIMARY KEY (id),
  KEY ix_auditoria_evento_1 (entidad_tipo,entidad_id,creado_en),
  KEY ix_auditoria_evento_2 (actor_id,creado_en),
  KEY ix_auditoria_evento_3 (trace_id),
  CONSTRAINT fk_auditoria_evento_1 FOREIGN KEY (actor_id) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
