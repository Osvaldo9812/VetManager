package com.vetmanager.medical;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import com.vetmanager.medical.ConsultationDtos.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile("mysql")
class ConsultationRepository {
    private static final String ROWS = """
            SELECT c.id,c.mascota_id,m.nombre AS mascota,u.nombre AS profesional,c.motivo,c.creado_en,c.cerrado_en
            FROM consulta c JOIN mascota m ON m.id=c.mascota_id
            JOIN veterinario v ON v.id=c.veterinario_id JOIN usuario u ON u.id=v.usuario_id
            """;
    private static final String ACCESS = """
            (v.usuario_id = :actor OR EXISTS (SELECT 1 FROM consulta_acceso ca
              WHERE ca.consulta_id=c.id AND ca.usuario_id=:actor AND ca.revocado_en IS NULL))
            """;
    private final EntityManager entities;
    private final JdbcClient db;

    ConsultationRepository(EntityManager entities, JdbcClient db) {
        this.entities = entities;
        this.db = db;
    }

    List<Summary> history(long actor, boolean draftsOnly, Long pet, int page) {
        return db.sql(ROWS + " WHERE " + ACCESS + """
                AND (:draftsOnly = FALSE OR c.cerrado_en IS NULL)
                AND (:pet IS NULL OR c.mascota_id = :pet)
                ORDER BY c.creado_en DESC,c.id DESC LIMIT 21 OFFSET :offset
                """).param("actor", actor).param("draftsOnly", draftsOnly)
                .param("pet", pet, java.sql.Types.BIGINT).param("offset", page * 20)
                .query(this::summaryRow).list();
    }

    Summary summary(long id, long actor, boolean draftsOnly) {
        return db.sql(ROWS + " WHERE c.id=:id AND " + ACCESS + " AND (:draftsOnly = FALSE OR c.cerrado_en IS NULL)")
                .param("id", id).param("actor", actor).param("draftsOnly", draftsOnly).query(this::summaryRow).optional()
                .orElseThrow(() -> new MedicalError(404, "Consulta no encontrada."));
    }

    private Summary summaryRow(ResultSet rs, int row) throws SQLException {
        return new Summary(rs.getString("id"), rs.getString("mascota_id"), rs.getString("mascota"),
                rs.getString("profesional"), rs.getString("motivo"), instant(rs, "creado_en"), instant(rs, "cerrado_en"));
    }

    Consultation consultation(long id, boolean lock) {
        var result = entities.find(Consultation.class, id, lock ? LockModeType.PESSIMISTIC_WRITE : LockModeType.NONE);
        if (result == null) throw new MedicalError(404, "Consulta no encontrada.");
        return result;
    }

    void bump(Consultation consultation) { entities.lock(consultation, LockModeType.PESSIMISTIC_FORCE_INCREMENT); }
    void refreshLocked(Consultation consultation) { entities.refresh(consultation, LockModeType.PESSIMISTIC_WRITE); }
    void flush() { entities.flush(); }
    void create(Consultation consultation) { entities.persist(consultation); }

    long recordForPet(long pet) {
        return db.sql("""
                SELECT e.id FROM expediente e JOIN mascota m ON m.id=e.mascota_id
                WHERE m.id=? AND m.archivado_en IS NULL FOR UPDATE
                """).param(pet).query(Long.class).optional()
                .orElseThrow(() -> new MedicalError(422, "Selecciona un paciente activo con expediente."));
    }

    List<Option> veterinarians(long actor) {
        return db.sql("""
                SELECT v.id,u.nombre FROM veterinario v JOIN usuario u ON u.id=v.usuario_id
                WHERE v.usuario_id=? AND v.activo AND u.desactivado_en IS NULL AND EXISTS
                (SELECT 1 FROM usuario_rol ur JOIN rol r ON r.id=ur.rol_id
                 WHERE ur.usuario_id=u.id AND r.codigo='VETERINARIAN')
                """).param(actor).query((rs, n) -> new Option(rs.getString(1),rs.getString(2))).list();
    }

    boolean hasConsultation(long appointment) {
        return db.sql("SELECT EXISTS(SELECT 1 FROM consulta WHERE cita_id=?)").param(appointment).query(Boolean.class).single();
    }

    List<Option> diagnoses() {
        return db.sql("SELECT id,CONCAT(nombre,' · ',codigo) FROM diagnostico_catalogo ORDER BY nombre,id")
                .query((rs,n) -> new Option(rs.getString(1),rs.getString(2))).list();
    }

    boolean validDiagnosis(long id) { return entities.find(DiagnosisCatalog.class, id) != null; }

    void setDiagnoses(long id, List<DiagnosisInput> selections) {
        db.sql("DELETE FROM diagnostico WHERE consulta_id=?").param(id).update();
        for (var selection : selections) entities.persist(new Diagnosis(id, selection));
    }

    List<Selected> selections(long consultation) {
        return db.sql("""
                SELECT d.catalogo_id,c.nombre,d.certeza FROM diagnostico d
                JOIN diagnostico_catalogo c ON c.id=d.catalogo_id WHERE d.consulta_id=? ORDER BY c.nombre,c.id
                """).param(consultation).query((rs,n) -> new Selected(rs.getString(1),rs.getString(2),
                Certainty.valueOf(rs.getString(3)))).list();
    }

    void addDiagnosis(CatalogInput input) {
        entities.persist(new DiagnosisCatalog(input.code(), input.name().strip()));
        entities.flush();
    }

    List<VitalDefinition> vitals() {
        return db.sql("SELECT codigo,nombre,unidad,minimo,maximo FROM signo_catalogo ORDER BY nombre,codigo")
                .query((rs,n) -> new VitalDefinition(rs.getString(1),rs.getString(2),rs.getString(3),
                        rs.getBigDecimal(4),rs.getBigDecimal(5))).list();
    }

    void addVital(VitalInput input) {
        db.sql("INSERT INTO signo_catalogo(codigo,nombre,unidad,minimo,maximo) VALUES (?,?,?,?,?)")
                .params(input.code(),input.name().strip(),input.unit().strip(),input.min(),input.max()).update();
    }

    void addAmendment(long id, long vet, Correction input) {
        db.sql("INSERT INTO consulta_enmienda(consulta_id,veterinario_id,motivo,contenido) VALUES (?,?,?,?)")
                .params(id,vet,input.reason().strip(),input.content().strip()).update();
    }

    List<Amendment> amendments(long id) {
        return db.sql("""
                SELECT a.id,u.nombre,a.creado_en,a.motivo,a.contenido FROM consulta_enmienda a
                JOIN veterinario v ON v.id=a.veterinario_id JOIN usuario u ON u.id=v.usuario_id
                WHERE a.consulta_id=? ORDER BY a.id DESC
                """).param(id).query((rs,n) -> new Amendment(rs.getString(1),rs.getString(2),instant(rs,"creado_en"),
                rs.getString(4),rs.getString(5))).list();
    }

    void recordWeight(long pet, long actor, BigDecimal weight, LocalDateTime time, long consultation) {
        db.sql("INSERT INTO mascota_peso(mascota_id,autor_id,kg,medido_en,contexto) VALUES (?,?,?,?,?)")
                .params(pet,actor,weight,time,"Consulta #" + consultation).update();
    }

    private static Instant instant(ResultSet rs, String field) throws SQLException {
        LocalDateTime value = rs.getObject(field, LocalDateTime.class);
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }
}
