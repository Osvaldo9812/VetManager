CREATE TABLE lab_laboratorio (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,nombre VARCHAR(160) NOT NULL UNIQUE,
 creado_por BIGINT UNSIGNED NOT NULL,FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE lab_metodo (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,nombre VARCHAR(160) NOT NULL UNIQUE,
 creado_por BIGINT UNSIGNED NOT NULL,FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE lab_tipo_muestra (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,nombre VARCHAR(160) NOT NULL UNIQUE,
 creado_por BIGINT UNSIGNED NOT NULL,FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE lab_estudio (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,codigo VARCHAR(40) NOT NULL UNIQUE,nombre VARCHAR(160) NOT NULL,
 tipo_muestra_id BIGINT UNSIGNED NOT NULL,creado_por BIGINT UNSIGNED NOT NULL,
 FOREIGN KEY(tipo_muestra_id) REFERENCES lab_tipo_muestra(id),FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE lab_prueba (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,estudio_id BIGINT UNSIGNED NOT NULL,
 codigo VARCHAR(40) NOT NULL,nombre VARCHAR(160) NOT NULL,creado_por BIGINT UNSIGNED NOT NULL,
 UNIQUE KEY uq_prueba_codigo(estudio_id,codigo),
 FOREIGN KEY(estudio_id) REFERENCES lab_estudio(id),FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE lab_referencia (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,prueba_id BIGINT UNSIGNED NOT NULL,especie_id BIGINT UNSIGNED NOT NULL,
 metodo_id BIGINT UNSIGNED NOT NULL,laboratorio_id BIGINT UNSIGNED NOT NULL,version INT NOT NULL CHECK(version>0),
 unidad VARCHAR(80) NOT NULL,minimo DECIMAL(20,6) NULL,maximo DECIMAL(20,6) NULL,texto VARCHAR(1000) NULL,
 creado_por BIGINT UNSIGNED NOT NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 UNIQUE KEY uq_referencia_version(prueba_id,especie_id,metodo_id,laboratorio_id,version),
 FOREIGN KEY(prueba_id) REFERENCES lab_prueba(id),FOREIGN KEY(especie_id) REFERENCES especie(id),
 FOREIGN KEY(metodo_id) REFERENCES lab_metodo(id),FOREIGN KEY(laboratorio_id) REFERENCES lab_laboratorio(id),
 FOREIGN KEY(creado_por) REFERENCES usuario(id),CHECK(minimo IS NULL OR maximo IS NULL OR minimo<=maximo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE lab_solicitud (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,consulta_id BIGINT UNSIGNED NOT NULL,mascota_id BIGINT UNSIGNED NOT NULL,
 especie_id BIGINT UNSIGNED NOT NULL,estudio_id BIGINT UNSIGNED NOT NULL,metodo_id BIGINT UNSIGNED NOT NULL,
 laboratorio_id BIGINT UNSIGNED NOT NULL,asignado_id BIGINT UNSIGNED NOT NULL,creado_por BIGINT UNSIGNED NOT NULL,
 motivo TEXT NOT NULL,estado VARCHAR(20) NOT NULL DEFAULT 'REQUESTED'
 CHECK(estado IN ('REQUESTED','COLLECTED','PROCESSING','COMPLETED','CANCELLED')),
 version BIGINT NOT NULL DEFAULT 0,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 KEY ix_lab_solicitud_historial(mascota_id,creado_en,id),KEY ix_lab_asignado(asignado_id,estado,id),
 FOREIGN KEY(consulta_id,mascota_id) REFERENCES consulta(id,mascota_id),FOREIGN KEY(especie_id) REFERENCES especie(id),
 FOREIGN KEY(estudio_id) REFERENCES lab_estudio(id),FOREIGN KEY(metodo_id) REFERENCES lab_metodo(id),
 FOREIGN KEY(laboratorio_id) REFERENCES lab_laboratorio(id),FOREIGN KEY(asignado_id) REFERENCES usuario(id),
 FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE lab_solicitud_prueba (
 solicitud_id BIGINT UNSIGNED NOT NULL,prueba_id BIGINT UNSIGNED NOT NULL,PRIMARY KEY(solicitud_id,prueba_id),
 FOREIGN KEY(solicitud_id) REFERENCES lab_solicitud(id),FOREIGN KEY(prueba_id) REFERENCES lab_prueba(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE lab_muestra (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,solicitud_id BIGINT UNSIGNED NOT NULL,codigo VARCHAR(80) NOT NULL UNIQUE,
 tipo_muestra_id BIGINT UNSIGNED NOT NULL,recolectado_en DATETIME(6) NOT NULL,observaciones TEXT NULL,
 creado_por BIGINT UNSIGNED NOT NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 KEY ix_lab_muestra(solicitud_id,id),
 FOREIGN KEY(solicitud_id) REFERENCES lab_solicitud(id),FOREIGN KEY(tipo_muestra_id) REFERENCES lab_tipo_muestra(id),
 FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE lab_resultado (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,solicitud_id BIGINT UNSIGNED NOT NULL,version INT NOT NULL CHECK(version>0),
 observado_en DATETIME(6) NOT NULL,observaciones TEXT NULL,motivo_correccion VARCHAR(255) NULL,
 creado_por BIGINT UNSIGNED NOT NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 UNIQUE KEY uq_lab_resultado_version(solicitud_id,version),
 FOREIGN KEY(solicitud_id) REFERENCES lab_solicitud(id),FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE lab_resultado_valor (
 resultado_id BIGINT UNSIGNED NOT NULL,prueba_id BIGINT UNSIGNED NOT NULL,valor VARCHAR(1000) NOT NULL,
 unidad VARCHAR(80) NOT NULL,referencia JSON NULL,PRIMARY KEY(resultado_id,prueba_id),
 FOREIGN KEY(resultado_id) REFERENCES lab_resultado(id),FOREIGN KEY(prueba_id) REFERENCES lab_prueba(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE lab_revision (
 resultado_id BIGINT UNSIGNED PRIMARY KEY,decision VARCHAR(24) NOT NULL CHECK(decision IN ('ACCEPTED','REQUIRES_CORRECTION')),
 comentario TEXT NOT NULL,veterinario_id BIGINT UNSIGNED NOT NULL,creado_por BIGINT UNSIGNED NOT NULL,
 creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY(resultado_id) REFERENCES lab_resultado(id),FOREIGN KEY(veterinario_id) REFERENCES veterinario(id),
 FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE lab_documento (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,solicitud_id BIGINT UNSIGNED NOT NULL,nombre VARCHAR(120) NOT NULL,
 tipo VARCHAR(32) NOT NULL,datos MEDIUMBLOB NOT NULL,creado_por BIGINT UNSIGNED NOT NULL,
 creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 KEY ix_lab_documento(solicitud_id,id),FOREIGN KEY(solicitud_id) REFERENCES lab_solicitud(id),
 FOREIGN KEY(creado_por) REFERENCES usuario(id),CHECK(OCTET_LENGTH(datos) BETWEEN 1 AND 2097152)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE lab_evento (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,solicitud_id BIGINT UNSIGNED NOT NULL,tipo VARCHAR(40) NOT NULL,
 detalle VARCHAR(1000) NOT NULL,creado_por BIGINT UNSIGNED NOT NULL,creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 KEY ix_lab_evento(solicitud_id,id),FOREIGN KEY(solicitud_id) REFERENCES lab_solicitud(id),FOREIGN KEY(creado_por) REFERENCES usuario(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO permiso(codigo) VALUES ('LAB_READ'),('LAB_REQUEST'),('LAB_PROCESS'),('LAB_REVIEW'),('LAB_CONFIG')
ON DUPLICATE KEY UPDATE codigo=permiso.codigo;
INSERT INTO rol_permiso(rol_id,permiso_id)
SELECT r.id,p.id FROM rol r CROSS JOIN permiso p
WHERE ((r.codigo='VETERINARIAN' AND p.codigo IN ('LAB_READ','LAB_REQUEST','LAB_PROCESS','LAB_REVIEW'))
 OR (r.codigo='ASSISTANT' AND p.codigo IN ('LAB_READ','LAB_PROCESS'))
 OR (r.codigo='ADMIN' AND p.codigo='LAB_CONFIG'))
AND NOT EXISTS(SELECT 1 FROM rol_permiso rp WHERE rp.rol_id=r.id AND rp.permiso_id=p.id);
