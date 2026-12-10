-- Technical access events contain no credentials, clinical bodies or arbitrary URLs.
CREATE TABLE seguridad_evento (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
 creado_en DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 actor_id BIGINT UNSIGNED NULL,
 accion VARCHAR(12) NOT NULL,
 modulo VARCHAR(32) NOT NULL,
 registro_id BIGINT UNSIGNED NULL,
 resultado VARCHAR(12) NOT NULL CHECK(resultado IN ('PERMITIDO','RECHAZADO')),
 http_status SMALLINT UNSIGNED NOT NULL CHECK(http_status BETWEEN 100 AND 599),
 ip VARCHAR(64) CHARACTER SET ascii NULL,
 trace_id VARCHAR(80) CHARACTER SET ascii NULL,
 KEY ix_seguridad_fecha(creado_en,id),
 KEY ix_seguridad_actor(actor_id,creado_en),
 KEY ix_seguridad_registro(modulo,registro_id,creado_en)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
-- actor_id is an immutable identifier snapshot: no cascading deletion of security history.
