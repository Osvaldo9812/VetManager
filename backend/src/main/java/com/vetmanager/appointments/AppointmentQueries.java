package com.vetmanager.appointments;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vetmanager.appointments.AppointmentDtos.*;
import com.vetmanager.appointments.AppointmentRules.Period;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile("mysql")
class AppointmentQueries {
    private static final String OPEN = "('PENDING','CONFIRMED','CHECKED_IN','IN_PROGRESS')";
    private static final String ROWS = """
            SELECT c.id, c.mascota_id, m.nombre AS mascota, c.veterinario_id, uv.nombre AS veterinario,
                   CONCAT(p.nombre, ' ', p.apellidos) AS propietario, c.inicio, c.fin, c.motivo, c.estado,
                   COALESCE(ua.nombre, uc.nombre) AS actor
            FROM cita c JOIN mascota m ON m.id = c.mascota_id JOIN veterinario v ON v.id = c.veterinario_id
            JOIN usuario uv ON uv.id = v.usuario_id LEFT JOIN propietario p ON p.id = c.propietario_id
            LEFT JOIN usuario ua ON ua.id = c.actualizado_por LEFT JOIN usuario uc ON uc.id = c.creado_por
            """;
    private final JdbcClient db;
    private final ObjectMapper json;
    private final ZoneId zone;

    AppointmentQueries(JdbcClient db, ObjectMapper json, @Value("${vet.agenda.zone}") String zone) {
        this.db = db;
        this.json = json;
        this.zone = ZoneId.of(zone);
    }

    ZoneId zone() {
        return zone;
    }

    List<Row> list(Instant from, Instant to, Long vet) {
        return db.sql(ROWS + """
                WHERE c.sucursal_id=:branch AND c.inicio >= :from AND c.inicio < :to AND (:vet IS NULL OR c.veterinario_id = :vet)
                ORDER BY c.inicio, c.id
                """).param("branch",com.vetmanager.branches.BranchScope.id()).param("from", utc(from)).param("to", utc(to)).param("vet", vet, java.sql.Types.BIGINT)
                .query(this::mapRow).list();
    }

    List<Row> upcoming(Instant now, Long vet) {
        return db.sql(ROWS + " WHERE c.sucursal_id=:branch AND c.inicio >= :now AND c.estado IN " + OPEN + """
                AND (:vet IS NULL OR c.veterinario_id = :vet) ORDER BY c.inicio, c.id LIMIT 20
                """).param("branch",com.vetmanager.branches.BranchScope.id()).param("now", utc(now)).param("vet", vet, java.sql.Types.BIGINT).query(this::mapRow).list();
    }

    Row row(long id) {
        return db.sql(ROWS + " WHERE c.id = ? AND c.sucursal_id=?").params(id,com.vetmanager.branches.BranchScope.id()).query(this::mapRow).optional()
                .orElseThrow(AgendaError::missing);
    }

    long vetOf(long id) {
        return db.sql("SELECT veterinario_id FROM cita WHERE id = ? AND sucursal_id=?").params(id,com.vetmanager.branches.BranchScope.id()).query(Long.class)
                .optional().orElseThrow(AgendaError::missing);
    }

    boolean lockVet(long id) {
        db.sql("SELECT id FROM veterinario WHERE id = ? FOR UPDATE").param(id).query(Long.class).optional()
                .orElseThrow(() -> AgendaError.invalid("Selecciona un veterinario válido."));
        return db.sql("""
                SELECT v.activo AND u.desactivado_en IS NULL AND EXISTS (
                  SELECT 1 FROM usuario_rol ur JOIN rol r ON r.id = ur.rol_id
                  WHERE ur.usuario_id = u.id AND r.codigo = 'VETERINARIAN')
                FROM veterinario v JOIN usuario u ON u.id = v.usuario_id WHERE v.id = ?
                """).param(id).query(Boolean.class).optional()
                .orElseThrow(() -> AgendaError.invalid("Selecciona un veterinario válido."));
    }

    List<Option> vets() {
        return db.sql("""
                SELECT v.id, u.nombre FROM veterinario v JOIN usuario u ON u.id = v.usuario_id
                WHERE v.activo AND u.desactivado_en IS NULL AND EXISTS (
                  SELECT 1 FROM usuario_rol ur JOIN rol r ON r.id = ur.rol_id
                  WHERE ur.usuario_id = u.id AND r.codigo = 'VETERINARIAN')
                ORDER BY u.nombre, v.id
                """).query(this::option).list();
    }

    List<Option> eligibleUsers() {
        return db.sql("""
                SELECT u.id, u.nombre FROM usuario u JOIN usuario_rol ur ON ur.usuario_id = u.id
                JOIN rol r ON r.id = ur.rol_id
                WHERE r.codigo = 'VETERINARIAN' AND u.desactivado_en IS NULL ORDER BY u.nombre, u.id
                """).query(this::option).list();
    }

    Optional<Option> eligibleUser(long id) {
        return db.sql("""
                SELECT u.id, u.nombre FROM usuario u JOIN usuario_rol ur ON ur.usuario_id = u.id
                JOIN rol r ON r.id = ur.rol_id WHERE r.codigo = 'VETERINARIAN' AND u.desactivado_en IS NULL AND u.id = ?
                """).param(id).query(this::option).optional();
    }

    Optional<Long> vetForUser(long user) {
        return db.sql("SELECT id FROM veterinario WHERE usuario_id = ?").param(user).query(Long.class).optional();
    }

    long provision(long user, long actor) {
        db.sql("SELECT id FROM usuario WHERE id = ? FOR UPDATE").param(user).query(Long.class)
                .optional().orElseThrow(() -> AgendaError.invalid("La cuenta no existe."));
        if (eligibleUser(user).isEmpty()) throw AgendaError.invalid("Selecciona una cuenta veterinaria activa.");
        db.sql("""
                INSERT INTO veterinario (usuario_id, activo, creado_por) VALUES (?, TRUE, ?)
                ON DUPLICATE KEY UPDATE activo = TRUE
                """).params(user, actor).update();
        return vetForUser(user).orElseThrow();
    }

    List<Option> owners(String q) {
        return db.sql("""
                SELECT id, CONCAT(nombre, ' ', apellidos) AS nombre FROM propietario
                WHERE archivado_en IS NULL AND CONCAT(nombre, ' ', apellidos) LIKE ? ESCAPE '!'
                ORDER BY nombre, id LIMIT 30
                """).param("%" + (q == null ? "" : q.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_")) + "%")
                .query(this::option).list();
    }

    List<Option> pets(long owner) {
        return db.sql("""
                SELECT m.id, CONCAT(m.nombre, ' · ', m.codigo) AS nombre
                FROM responsabilidad r JOIN mascota m ON m.id = r.mascota_id JOIN propietario p ON p.id = r.propietario_id
                WHERE r.propietario_id = ? AND r.hasta IS NULL AND m.archivado_en IS NULL AND p.archivado_en IS NULL
                ORDER BY m.nombre, m.id
                """).param(owner).query(this::option).list();
    }

    long lockPatient(long pet) {
        db.sql("SELECT id FROM mascota WHERE id = ? AND archivado_en IS NULL FOR UPDATE")
                .param(pet).query(Long.class).optional()
                .orElseThrow(() -> AgendaError.invalid("Selecciona un paciente activo."));
        return db.sql("""
                SELECT p.id FROM responsabilidad r JOIN propietario p ON p.id = r.propietario_id
                WHERE r.vigente = ? AND p.archivado_en IS NULL
                """).param(pet).query(Long.class).optional()
                .orElseThrow(() -> AgendaError.invalid("El paciente requiere un responsable activo."));
    }

    List<Window> windows(long vet) {
        return db.sql("SELECT dia, inicio, fin FROM horario_veterinario WHERE veterinario_id = ? ORDER BY dia, inicio")
                .param(vet).query((rs, row) -> new Window(rs.getInt("dia"), rs.getObject("inicio", LocalTime.class),
                        rs.getObject("fin", LocalTime.class))).list();
    }

    List<Block> blocks(long vet, Instant now) {
        return db.sql("SELECT inicio, fin, motivo FROM bloqueo_agenda WHERE veterinario_id = ? AND fin > ? ORDER BY inicio")
                .params(vet, utc(now)).query((rs, row) -> {
                    var start = instant(rs, "inicio").atZone(zone);
                    return new Block(start.toLocalDate(), start.toLocalTime(), instant(rs, "fin").atZone(zone).toLocalTime(),
                            rs.getString("motivo"));
                }).list();
    }

    List<Period> blocked(long vet, Instant from, Instant to) {
        return periods("SELECT inicio, fin FROM bloqueo_agenda WHERE veterinario_id = ? AND inicio < ? AND fin > ?",
                vet, utc(to), utc(from));
    }

    List<Period> occupied(long vet, Instant from, Instant to, Long excluded) {
        return db.sql("SELECT inicio, fin FROM cita WHERE veterinario_id = :vet AND estado IN " + OPEN
                + " AND inicio < :end AND fin > :start AND (:excluded IS NULL OR id <> :excluded)")
                .param("vet", vet).param("end", utc(to)).param("start", utc(from))
                .param("excluded", excluded, java.sql.Types.BIGINT).query(this::mapPeriod).list();
    }

    List<Period> future(long vet, Instant now) {
        return periods("SELECT inicio, fin FROM cita WHERE veterinario_id = ? AND estado IN " + OPEN + " AND fin > ?",
                vet, utc(now));
    }

    boolean hasOpenConsultation(long id) {
        return db.sql("SELECT EXISTS(SELECT 1 FROM consulta WHERE cita_id = ? AND cerrado_en IS NULL)")
                .param(id).query(Boolean.class).single();
    }

    boolean hasConsultation(long id) {
        return db.sql("SELECT EXISTS(SELECT 1 FROM consulta WHERE cita_id = ?)")
                .param(id).query(Boolean.class).single();
    }

    void configure(long vet, long actor, List<Window> windows, List<Block> blocks, List<Period> exceptions, Instant now) {
        db.sql("DELETE FROM horario_veterinario WHERE veterinario_id = ?").param(vet).update();
        for (Window window : windows) {
            db.sql("INSERT INTO horario_veterinario (veterinario_id,dia,inicio,fin,creado_por) VALUES (?,?,?,?,?)")
                    .params(vet, window.day(), window.start(), window.end(), actor).update();
        }
        db.sql("DELETE FROM bloqueo_agenda WHERE veterinario_id = ? AND fin > ?").params(vet, utc(now)).update();
        for (int i = 0; i < blocks.size(); i++) {
            Period period = exceptions.get(i);
            db.sql("INSERT INTO bloqueo_agenda (veterinario_id,inicio,fin,motivo,creado_por) VALUES (?,?,?,?,?)")
                    .params(vet, utc(period.start()), utc(period.end()), blocks.get(i).reason().strip(), actor).update();
        }
        db.sql("""
                INSERT INTO auditoria_evento (actor_id,accion,entidad_tipo,entidad_id,trace_id,metadatos)
                VALUES (:actor,'CONFIGURAR_AGENDA','veterinario',:vet,:trace,JSON_OBJECT('franjas',:windows,'bloqueos',:blocks))
                """).param("actor", actor).param("vet", vet).param("trace", org.slf4j.MDC.get("traceId"), java.sql.Types.VARCHAR)
                .param("windows", windows.size()).param("blocks", blocks.size()).update();
    }

    void event(long id, long actor, String type, Snapshot before, Snapshot after, String reason) {
        db.sql("""
                INSERT INTO cita_evento (cita_id,creado_por,tipo,antes,despues,motivo)
                VALUES (:id,:actor,:type,:before,:after,:reason)
                """).param("id", id).param("actor", actor).param("type", type)
                .param("before", before == null ? null : encode(before), java.sql.Types.VARCHAR)
                .param("after", encode(after)).param("reason", reason, java.sql.Types.VARCHAR).update();
    }

    List<Event> history(long id) {
        return db.sql("""
                SELECT e.id,e.tipo,e.creado_en,e.motivo,e.antes,e.despues,u.nombre
                FROM cita_evento e LEFT JOIN usuario u ON u.id = e.creado_por WHERE e.cita_id = ?
                ORDER BY e.creado_en DESC,e.id DESC
                """).param(id).query((rs, row) -> new Event(rs.getString("id"), rs.getString("tipo"),
                        rs.getString("nombre"), instant(rs, "creado_en"), rs.getString("motivo"),
                        decode(rs.getString("antes")), decode(rs.getString("despues")))).list();
    }

    private List<Period> periods(String sql, Object... params) {
        return db.sql(sql).params(params).query(this::mapPeriod).list();
    }

    private Period mapPeriod(ResultSet rs, int row) throws SQLException {
        return new Period(instant(rs, "inicio"), instant(rs, "fin"));
    }

    private Option option(ResultSet rs, int row) throws SQLException {
        return new Option(rs.getString("id"), rs.getString("nombre"));
    }

    private Row mapRow(ResultSet rs, int row) throws SQLException {
        Instant start = instant(rs, "inicio"), end = instant(rs, "fin");
        var local = start.atZone(zone);
        return new Row(rs.getString("id"), rs.getString("mascota_id"), rs.getString("mascota"),
                rs.getString("propietario"), rs.getString("veterinario_id"), rs.getString("veterinario"), start, end,
                local.toLocalDate(), local.toLocalTime(), (int) java.time.Duration.between(start, end).toMinutes(),
                rs.getString("motivo"), Status.valueOf(rs.getString("estado")), rs.getString("actor"));
    }

    private String encode(Snapshot snapshot) {
        try {
            return json.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("No se pudo registrar la trazabilidad de la cita.", exception);
        }
    }

    private Snapshot decode(String value) {
        try {
            return value == null ? null : json.readValue(value, Snapshot.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("No se pudo leer la trazabilidad de la cita.", exception);
        }
    }

    static LocalDateTime utc(Instant value) {
        return LocalDateTime.ofInstant(value, ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet rs, String field) throws SQLException {
        return rs.getObject(field, LocalDateTime.class).toInstant(ZoneOffset.UTC);
    }
}
