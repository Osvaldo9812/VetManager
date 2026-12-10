package com.vetmanager.security;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
@Profile("mysql")
class AuthSessionStore {

    private final JdbcClient jdbc;

    AuthSessionStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    long create(long userId, Instant expiry) {
        var keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO sesion (usuario_id, expira_en) VALUES (?, ?)")
                .param(userId).param(LocalDateTime.ofInstant(expiry, ZoneOffset.UTC)).update(keys);
        return keys.getKeyAs(Number.class).longValue();
    }

    boolean isActive(long id, long userId) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM sesion
                WHERE id = ? AND usuario_id = ? AND revocada_en IS NULL AND expira_en > CURRENT_TIMESTAMP(6)
                """).param(id).param(userId).query(Long.class).single() == 1;
    }

    Optional<Long> sessionFor(byte[] hash) {
        return jdbc.sql("SELECT sesion_id FROM token_renovacion WHERE huella = ?")
                .param(hash).query(Long.class).optional();
    }

    Session lock(long id) {
        return jdbc.sql("SELECT usuario_id, expira_en, revocada_en FROM sesion WHERE id = ? FOR UPDATE")
                .param(id).query((rs, row) -> new Session(rs.getLong("usuario_id"),
                        rs.getObject("expira_en", LocalDateTime.class).toInstant(ZoneOffset.UTC),
                        rs.getObject("revocada_en") != null)).single();
    }

    Refresh lockToken(byte[] hash) {
        return jdbc.sql("SELECT expira_en, consumido_en FROM token_renovacion WHERE huella = ? FOR UPDATE")
                .param(hash).query((rs, row) -> new Refresh(
                        rs.getObject("expira_en", LocalDateTime.class).toInstant(ZoneOffset.UTC),
                        rs.getObject("consumido_en") != null)).single();
    }

    void addToken(long sessionId, byte[] hash, Instant expiry) {
        jdbc.sql("INSERT INTO token_renovacion (sesion_id, huella, expira_en) VALUES (?, ?, ?)")
                .param(sessionId).param(hash).param(LocalDateTime.ofInstant(expiry, ZoneOffset.UTC)).update();
    }

    void consume(byte[] hash) {
        jdbc.sql("UPDATE token_renovacion SET consumido_en = CURRENT_TIMESTAMP(6) WHERE huella = ?")
                .param(hash).update();
    }

    void revoke(long id) {
        jdbc.sql("UPDATE sesion SET revocada_en = CURRENT_TIMESTAMP(6) WHERE id = ? AND revocada_en IS NULL")
                .param(id).update();
    }

    record Session(long userId, Instant expiry, boolean revoked) {}
    record Refresh(Instant expiry, boolean consumed) {}
}
