package com.vetmanager.pets;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.vetmanager.pets.PetDtos.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile("mysql")
class PetQueries {
    private static final String JOINS = """
            FROM mascota m JOIN especie e ON e.id = m.especie_id
            LEFT JOIN responsabilidad r ON r.id = (
              SELECT h.id FROM responsabilidad h WHERE h.mascota_id = m.id
              ORDER BY (h.hasta IS NULL) DESC, h.desde DESC, h.id DESC LIMIT 1)
            LEFT JOIN propietario p ON p.id = r.propietario_id
            """;
    private static final String SUMMARY = """
            SELECT m.id, m.codigo, m.nombre, m.archivado_en, e.id AS especie_id, e.nombre AS especie,
                   p.id AS propietario_id, CONCAT(p.nombre, ' ', p.apellidos) AS propietario
            """;
    private static final String SCOPE = """
            (v.usuario_id = :actor OR EXISTS (
               SELECT 1 FROM consulta_acceso a
               WHERE a.consulta_id = c.id AND a.usuario_id = :actor AND a.revocado_en IS NULL))
            """;
    private final JdbcClient db;

    PetQueries(JdbcClient db) {
        this.db = db;
    }

    PetPage page(String q, Long owner, Long species, State state, int page, int size, Long scopedActor) {
        String filters = """
                WHERE m.nombre LIKE :term ESCAPE '!'
                AND (:owner IS NULL OR p.id = :owner)
                AND (:species IS NULL OR m.especie_id = :species)
                AND (:state = 'ALL' OR (:state = 'ACTIVE' AND m.archivado_en IS NULL)
                     OR (:state = 'ARCHIVED' AND m.archivado_en IS NOT NULL))
                AND (:actor IS NULL OR EXISTS (
                  SELECT 1 FROM consulta c JOIN veterinario v ON v.id = c.veterinario_id
                  WHERE c.mascota_id = m.id AND c.cerrado_en IS NULL AND
                """ + SCOPE + "))";
        var items = db.sql(SUMMARY + JOINS + filters + " ORDER BY m.nombre, m.id LIMIT :size OFFSET :offset")
                .param("size", size).param("offset", (long) page * size);
        var count = db.sql("SELECT COUNT(*) " + JOINS + filters);
        for (var query : List.of(items, count)) {
            query.param("term", PetRules.pattern(q)).param("owner", owner, java.sql.Types.BIGINT)
                    .param("species", species, java.sql.Types.BIGINT).param("state", state.name())
                    .param("actor", scopedActor, java.sql.Types.BIGINT);
        }
        return new PetPage(items.query(this::mapSummary).list(), count.query(Long.class).single(), page, size);
    }

    Summary summary(long id) {
        return db.sql(SUMMARY + JOINS + " WHERE m.id = ?").param(id).query(this::mapSummary)
                .optional().orElseThrow(PetError::missing);
    }

    List<Option> species() {
        return db.sql("SELECT id, nombre FROM especie WHERE activo ORDER BY nombre, id").query(this::option).list();
    }

    List<Option> breeds(long speciesId) {
        return db.sql("SELECT id, nombre FROM raza WHERE especie_id = ? AND activo ORDER BY nombre, id")
                .param(speciesId).query(this::option).list();
    }

    List<Option> owners(String q, Long id, boolean activeOnly) {
        return db.sql("""
                SELECT id, CONCAT(nombre, ' ', apellidos) AS nombre FROM propietario
                WHERE (:activeOnly = FALSE OR archivado_en IS NULL) AND (:id IS NULL OR id = :id)
                  AND CONCAT(nombre, ' ', apellidos) LIKE :term ESCAPE '!'
                ORDER BY nombre, id LIMIT 30
                """).param("id", id, java.sql.Types.BIGINT).param("activeOnly", activeOnly)
                .param("term", PetRules.pattern(q)).query(this::option).list();
    }

    Optional<Option> breed(Long id) {
        return id == null ? Optional.empty()
                : db.sql("SELECT id, nombre FROM raza WHERE id = ?").param(id).query(this::option).optional();
    }

    void requireCatalog(long species, Long breed) {
        if (!db.sql("SELECT EXISTS(SELECT 1 FROM especie WHERE id = ? AND activo)")
                .param(species).query(Boolean.class).single()
                || (breed != null && !db.sql("SELECT EXISTS(SELECT 1 FROM raza WHERE id = ? AND especie_id = ? AND activo)")
                        .params(breed, species).query(Boolean.class).single())) {
            throw PetError.invalid("Selecciona una especie activa y una raza de esa especie.");
        }
    }

    void lockOwner(long owner) {
        if (db.sql("SELECT id FROM propietario WHERE id = ? AND archivado_en IS NULL FOR UPDATE")
                .param(owner).query(Long.class).optional().isEmpty()) {
            throw PetError.invalid("Selecciona un propietario activo.");
        }
    }

    Optional<Long> currentOwner(long pet) {
        return db.sql("SELECT propietario_id FROM responsabilidad WHERE vigente = ?")
                .param(pet).query(Long.class).optional();
    }

    void closeOwner(long pet, long actor) {
        db.sql("""
                UPDATE responsabilidad SET hasta = GREATEST(UTC_TIMESTAMP(6), TIMESTAMPADD(MICROSECOND, 1, desde)),
                    actualizado_por = ? WHERE vigente = ?
                """).params(actor, pet).update();
    }

    void linkOwner(long pet, long owner, long actor) {
        db.sql("""
                INSERT INTO responsabilidad (mascota_id, propietario_id, desde, creado_por)
                SELECT :pet, :owner, GREATEST(UTC_TIMESTAMP(6), COALESCE(MAX(hasta), UTC_TIMESTAMP(6))), :actor
                FROM responsabilidad WHERE mascota_id = :pet
                """).params(Map.of("pet", pet, "owner", owner, "actor", actor)).update();
    }

    void createRecord(long pet, long actor) {
        db.sql("INSERT INTO expediente (mascota_id, creado_por) VALUES (?, ?)").params(pet, actor).update();
    }

    boolean scope(long pet, long actor, boolean openOnly) {
        return db.sql("""
                SELECT EXISTS(SELECT 1 FROM consulta c JOIN veterinario v ON v.id = c.veterinario_id
                WHERE c.mascota_id = :pet AND (:openOnly = FALSE OR c.cerrado_en IS NULL) AND
                """ + SCOPE + ")").params(Map.of("pet", pet, "actor", actor, "openOnly", openOnly))
                .query(Boolean.class).single();
    }

    boolean hospitalized(long pet) {
        return db.sql("SELECT EXISTS(SELECT 1 FROM hospitalizacion WHERE paciente_activo=?)")
                .param(pet).query(Boolean.class).single();
    }

    boolean surgicalCaseOpen(long pet) {
        return db.sql("SELECT EXISTS(SELECT 1 FROM cirugia WHERE mascota_id=? AND estado IN ('SCHEDULED','IN_PROGRESS'))")
                .param(pet).query(Boolean.class).single();
    }

    boolean laboratoryPending(long pet) {
        return db.sql("""
                SELECT EXISTS(SELECT 1 FROM lab_solicitud o WHERE o.mascota_id=? AND
                 (o.estado IN ('REQUESTED','COLLECTED','PROCESSING') OR (o.estado='COMPLETED' AND NOT EXISTS(
                  SELECT 1 FROM lab_resultado r JOIN lab_revision rv ON rv.resultado_id=r.id
                  WHERE r.solicitud_id=o.id AND r.version=(SELECT MAX(n.version) FROM lab_resultado n WHERE n.solicitud_id=o.id)))))
                """).param(pet).query(Boolean.class).single();
    }

    List<Visit> visits(long pet, long actor) {
        return db.sql("""
                SELECT c.id, c.creado_en, c.cerrado_en, c.motivo
                FROM consulta c JOIN veterinario v ON v.id = c.veterinario_id WHERE c.mascota_id = :pet AND
                """ + SCOPE + " ORDER BY c.creado_en DESC, c.id DESC").params(Map.of("pet", pet, "actor", actor))
                .query((rs, row) -> new Visit(rs.getString("id"), instant(rs, "creado_en"),
                        instant(rs, "cerrado_en"), rs.getString("motivo"))).list();
    }

    List<Vaccine> vaccines(long pet, long actor) {
        return db.sql("""
                SELECT a.id, a.aplicado_en, p.nombre, l.codigo, a.proxima_fecha
                FROM aplicacion a JOIN consulta c ON c.id = a.consulta_id
                JOIN veterinario v ON v.id = c.veterinario_id JOIN producto p ON p.id = a.producto_id
                JOIN lote l ON l.id = a.lote_id
                WHERE a.tipo = 'VACUNA' AND c.mascota_id = :pet AND
                """ + SCOPE + " ORDER BY a.aplicado_en DESC, a.id DESC").params(Map.of("pet", pet, "actor", actor))
                .query((rs, row) -> new Vaccine(rs.getString("id"), instant(rs, "aplicado_en"), rs.getString("nombre"),
                        rs.getString("codigo"), rs.getObject("proxima_fecha", LocalDate.class))).list();
    }

    void addWeight(long pet, long actor, WeightInput weight) {
        db.sql("INSERT INTO mascota_peso (mascota_id, autor_id, kg, medido_en, contexto) VALUES (?, ?, ?, ?, ?)")
                .params(pet, actor, weight.kg(), LocalDateTime.ofInstant(weight.measuredAt(), ZoneOffset.UTC),
                        weight.context().strip()).update();
    }

    List<Weight> weights(long pet) {
        return db.sql("SELECT id, kg, medido_en, contexto FROM mascota_peso WHERE mascota_id = ? ORDER BY medido_en DESC, id DESC")
                .param(pet).query((rs, row) -> new Weight(rs.getString("id"), rs.getBigDecimal("kg"),
                        instant(rs, "medido_en"), rs.getString("contexto"))).list();
    }

    boolean hasPhoto(long pet) {
        return db.sql("SELECT EXISTS(SELECT 1 FROM mascota_foto WHERE mascota_id = ?)").param(pet).query(Boolean.class).single();
    }

    byte[] photo(long pet) {
        return db.sql("SELECT contenido FROM mascota_foto WHERE mascota_id = ?")
                .param(pet).query((rs, row) -> rs.getBytes("contenido")).optional().orElseThrow(PetError::missing);
    }

    void savePhoto(long pet, long actor, byte[] image) {
        db.sql("""
                INSERT INTO mascota_foto (mascota_id, actualizado_por, contenido) VALUES (?, ?, ?) AS new_photo
                ON DUPLICATE KEY UPDATE actualizado_por = new_photo.actualizado_por, contenido = new_photo.contenido
                """).params(pet, actor, image).update();
    }

    void audit(long actor, long pet, String action) {
        db.sql("""
                INSERT INTO auditoria_evento (actor_id, accion, entidad_tipo, entidad_id, trace_id, metadatos)
                VALUES (:actor, :action, 'mascota', :id, :trace, JSON_OBJECT())
                """).param("actor", actor).param("action", action).param("id", pet)
                .param("trace", org.slf4j.MDC.get("traceId"), java.sql.Types.VARCHAR).update();
    }

    private Summary mapSummary(ResultSet rs, int row) throws SQLException {
        String ownerId = rs.getString("propietario_id");
        return new Summary(rs.getString("id"), rs.getString("codigo"), rs.getString("nombre"),
                new Option(rs.getString("especie_id"), rs.getString("especie")),
                ownerId == null ? null : new Option(ownerId, rs.getString("propietario")),
                rs.getObject("archivado_en") == null);
    }

    private Option option(ResultSet rs, int row) throws SQLException {
        return new Option(rs.getString("id"), rs.getString("nombre"));
    }

    private Instant instant(ResultSet rs, String name) throws SQLException {
        LocalDateTime value = rs.getObject(name, LocalDateTime.class);
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }
}
