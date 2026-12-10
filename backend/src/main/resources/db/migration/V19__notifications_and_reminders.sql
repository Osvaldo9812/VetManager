CREATE TABLE notificacion_regla (
 sucursal_id BIGINT UNSIGNED NOT NULL,tipo VARCHAR(30) NOT NULL,canal VARCHAR(16) NOT NULL,
 activa BOOLEAN NOT NULL DEFAULT FALSE,anticipacion_minutos INT NOT NULL DEFAULT 1440,
 asunto VARCHAR(160) NOT NULL,cuerpo VARCHAR(2000) NOT NULL,version BIGINT NOT NULL DEFAULT 0,
 actualizado_por BIGINT UNSIGNED NULL,actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 PRIMARY KEY(sucursal_id,tipo,canal),FOREIGN KEY(sucursal_id) REFERENCES sucursal(id),FOREIGN KEY(actualizado_por) REFERENCES usuario(id),
 CHECK(anticipacion_minutos BETWEEN 1 AND 525600),CHECK(canal IN ('INTERNAL','EMAIL','WHATSAPP'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE notificacion_autorizacion (
 sucursal_id BIGINT UNSIGNED PRIMARY KEY,email_autorizado BOOLEAN NOT NULL DEFAULT FALSE,
 actualizado_por BIGINT UNSIGNED NOT NULL,motivo VARCHAR(255) NOT NULL,
 actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),FOREIGN KEY(sucursal_id) REFERENCES sucursal(id),FOREIGN KEY(actualizado_por) REFERENCES usuario(id)
) ENGINE=InnoDB;
CREATE TABLE notificacion_preferencia (
 sucursal_id BIGINT UNSIGNED NOT NULL,destinatario VARCHAR(32) CHARACTER SET ascii NOT NULL,
 usuario_id BIGINT UNSIGNED NULL,propietario_id BIGINT UNSIGNED NULL,tipo VARCHAR(30) NOT NULL,canal VARCHAR(16) NOT NULL,
 habilitada BOOLEAN NOT NULL,destino VARCHAR(254) NULL,consentimiento VARCHAR(255) NOT NULL,
 actualizado_por BIGINT UNSIGNED NOT NULL,actualizado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 PRIMARY KEY(sucursal_id,destinatario,tipo,canal),FOREIGN KEY(sucursal_id) REFERENCES sucursal(id),FOREIGN KEY(usuario_id) REFERENCES usuario(id),
 FOREIGN KEY(propietario_id) REFERENCES propietario(id),FOREIGN KEY(actualizado_por) REFERENCES usuario(id),
 CHECK((usuario_id IS NULL)<>(propietario_id IS NULL)),CHECK(canal IN ('INTERNAL','EMAIL','WHATSAPP'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE notificacion_seguimiento (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,consulta_id BIGINT UNSIGNED NOT NULL,programado_en DATETIME(6) NOT NULL,
 completado_en DATETIME(6) NULL,creado_por BIGINT UNSIGNED NOT NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(consulta_id) REFERENCES consulta(id),FOREIGN KEY(creado_por) REFERENCES usuario(id),UNIQUE KEY uq_notif_seguimiento(consulta_id,programado_en),KEY ix_notif_seguimiento(programado_en,consulta_id)
) ENGINE=InnoDB;
CREATE TABLE notificacion_generada (
 sucursal_id BIGINT UNSIGNED NOT NULL,tipo VARCHAR(30) NOT NULL,canal VARCHAR(16) NOT NULL,origen_id BIGINT UNSIGNED NOT NULL,
 marca VARCHAR(120) CHARACTER SET ascii NOT NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 PRIMARY KEY(sucursal_id,tipo,canal,origen_id,marca),FOREIGN KEY(sucursal_id) REFERENCES sucursal(id)
) ENGINE=InnoDB;
CREATE TABLE notificacion (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,sucursal_id BIGINT UNSIGNED NOT NULL,tipo VARCHAR(30) NOT NULL,canal VARCHAR(16) NOT NULL,
 origen_id BIGINT UNSIGNED NOT NULL,marca VARCHAR(120) CHARACTER SET ascii NOT NULL,destinatario VARCHAR(32) CHARACTER SET ascii NOT NULL,
 usuario_id BIGINT UNSIGNED NULL,propietario_id BIGINT UNSIGNED NULL,asunto VARCHAR(160) NOT NULL,cuerpo VARCHAR(2000) NOT NULL,
 plantilla_version BIGINT NOT NULL,programada_en DATETIME(6) NOT NULL,vence_en DATETIME(6) NOT NULL,
 estado VARCHAR(20) NOT NULL DEFAULT 'QUEUED',intentos INT NOT NULL DEFAULT 0,proximo_intento DATETIME(6) NOT NULL,
 bloqueo CHAR(36) CHARACTER SET ascii NULL,bloqueada_en DATETIME(6) NULL,codigo VARCHAR(60) NULL,
 leida_en DATETIME(6) NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),finalizada_en DATETIME(6) NULL,
 UNIQUE KEY uq_notif_destino(sucursal_id,tipo,canal,origen_id,marca,destinatario),KEY ix_notif_cola(estado,proximo_intento,id),
 KEY ix_notif_bandeja(sucursal_id,usuario_id,canal,estado,creado_en,id),FOREIGN KEY(sucursal_id) REFERENCES sucursal(id),
 FOREIGN KEY(usuario_id) REFERENCES usuario(id),FOREIGN KEY(propietario_id) REFERENCES propietario(id),
 CHECK((usuario_id IS NULL)<>(propietario_id IS NULL)),CHECK(canal IN ('INTERNAL','EMAIL','WHATSAPP')),
 CHECK(estado IN ('QUEUED','PROCESSING','CREATED','ACCEPTED','RETRY','BLOCKED','FAILED','UNKNOWN','CANCELLED','SKIPPED')),
 CHECK(intentos BETWEEN 0 AND 3),CHECK(vence_en>programada_en)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE notificacion_intento (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,notificacion_id BIGINT UNSIGNED NOT NULL,numero INT NOT NULL,
 resultado VARCHAR(20) NOT NULL,codigo VARCHAR(60) NOT NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(notificacion_id) REFERENCES notificacion(id),KEY ix_notif_intento(notificacion_id,id)
) ENGINE=InnoDB;
CREATE TABLE notificacion_auditoria (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,sucursal_id BIGINT UNSIGNED NOT NULL,actor_id BIGINT UNSIGNED NULL,
 accion VARCHAR(40) NOT NULL,entidad_id BIGINT UNSIGNED NULL,datos JSON NOT NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(sucursal_id) REFERENCES sucursal(id),FOREIGN KEY(actor_id) REFERENCES usuario(id)
) ENGINE=InnoDB;
INSERT INTO permiso(codigo) VALUES('NOTIFICATIONS_READ'),('NOTIFICATIONS_MANAGE'),('NOTIFICATIONS_CONFIG'),('NOTIFICATIONS_FOLLOW_UP');
INSERT INTO rol_permiso(rol_id,permiso_id) SELECT r.id,p.id FROM rol r CROSS JOIN permiso p WHERE
 p.codigo='NOTIFICATIONS_READ' AND r.codigo IN ('ADMIN','VETERINARIAN','RECEPTIONIST','ASSISTANT','PHARMACIST','CASHIER')
 OR r.codigo='ADMIN' AND p.codigo IN ('NOTIFICATIONS_MANAGE','NOTIFICATIONS_CONFIG','NOTIFICATIONS_FOLLOW_UP')
 OR r.codigo='VETERINARIAN' AND p.codigo='NOTIFICATIONS_FOLLOW_UP';
