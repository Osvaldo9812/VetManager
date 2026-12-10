package com.vetmanager.medical;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile("mysql")
class MedicalRepository {
    private static final String CONSULTATION_SCOPE = """
            (c.veterinario_id = :vet OR EXISTS (
                SELECT 1 FROM consulta_acceso ca WHERE ca.consulta_id = c.id
                AND ca.usuario_id = :actor AND ca.revocado_en IS NULL))
            """;
    private final JdbcClient db;

    MedicalRepository(JdbcClient db) { this.db = db; }

    record Patient(long recordId, String name, String allergies, String chronic, boolean archived) {}

    Patient patient(long pet, boolean lock) {
        return db.sql("""
                SELECT e.id, m.nombre, m.alergias, m.enfermedades_cronicas, m.archivado_en
                FROM expediente e JOIN mascota m ON m.id = e.mascota_id WHERE m.id = ?
                """ + (lock ? " FOR UPDATE" : "")).param(pet)
                .query((rs, n) -> new Patient(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getObject(5) != null)).optional()
                .orElseThrow(() -> new MedicalError(404, "Expediente no encontrado."));
    }

    long authorizedVet(long pet, long actor) {
        return db.sql("""
                SELECT v.id FROM veterinario v JOIN usuario u ON u.id = v.usuario_id
                WHERE v.usuario_id = :actor AND v.activo AND u.desactivado_en IS NULL
                AND EXISTS (SELECT 1 FROM usuario_rol ur JOIN rol r ON r.id = ur.rol_id
                    WHERE ur.usuario_id = u.id AND r.codigo = 'VETERINARIAN')
                AND (EXISTS (SELECT 1 FROM cita a WHERE a.mascota_id = :pet AND a.veterinario_id = v.id
                    AND a.estado IN ('CONFIRMED','CHECKED_IN','IN_PROGRESS','COMPLETED'))
                    OR EXISTS (SELECT 1 FROM consulta c WHERE c.mascota_id = :pet
                    AND (c.veterinario_id = v.id OR EXISTS (SELECT 1 FROM consulta_acceso ca
                        WHERE ca.consulta_id = c.id AND ca.usuario_id = :actor AND ca.revocado_en IS NULL))))
                """).params(Map.of("actor", actor, "pet", pet)).query(Long.class).optional()
                .orElseThrow(() -> new MedicalError(403, "No tienes acceso clínico a este paciente."));
    }

    List<MedicalHistory> history(long record) {
        return db.sql("""
                SELECT h.*, u.nombre AS profesional,
                    EXISTS(SELECT 1 FROM expediente_historia n WHERE n.corrige_id=h.id) AS corregido
                FROM expediente_historia h JOIN veterinario v ON v.id=h.veterinario_id
                JOIN usuario u ON u.id=v.usuario_id WHERE h.expediente_id=?
                ORDER BY h.ocurrido_en DESC, h.id DESC
                """).param(record).query((rs, n) -> historyRow(rs)).list();
    }

    MedicalHistory entry(long record, long id) {
        return db.sql("""
                SELECT h.*, u.nombre AS profesional,
                    EXISTS(SELECT 1 FROM expediente_historia n WHERE n.corrige_id=h.id) AS corregido
                FROM expediente_historia h JOIN veterinario v ON v.id=h.veterinario_id
                JOIN usuario u ON u.id=v.usuario_id WHERE h.expediente_id=? AND h.id=?
                """).params(record, id).query((rs, n) -> historyRow(rs)).optional()
                .orElseThrow(() -> new MedicalError(404, "Registro clínico no encontrado."));
    }

    private static MedicalHistory historyRow(ResultSet rs) throws SQLException {
        return new MedicalHistory(rs.getString("id"), MedicalHistory.Kind.valueOf(rs.getString("tipo")),
                rs.getString("titulo"), rs.getString("contenido"), instant(rs, "ocurrido_en"),
                instant(rs, "creado_en"), rs.getString("profesional"), rs.getString("corrige_id"),
                rs.getString("motivo_correccion"), rs.getBoolean("corregido"));
    }

    void append(long record, long vet, MedicalHistory.Input input, Long corrects, String reason) {
        db.sql("""
                INSERT INTO expediente_historia
                (expediente_id,veterinario_id,tipo,titulo,contenido,ocurrido_en,corrige_id,motivo_correccion)
                VALUES (:record,:vet,:kind,:title,:content,:date,:corrects,:reason)
                """).param("record", record).param("vet", vet).param("kind", input.kind().name())
                .param("title", input.title().strip()).param("content", input.content().strip())
                .param("date", LocalDateTime.ofInstant(input.occurredAt(), ZoneOffset.UTC))
                .param("corrects", corrects, java.sql.Types.BIGINT).param("reason", reason, java.sql.Types.VARCHAR).update();
    }

    List<MedicalRecord.TimelineItem> clinicalEvents(long record, long pet, long vet, long actor) {
        return db.sql("""
                SELECT 'CONSULTATION' AS tipo, c.creado_en AS fecha, c.motivo AS titulo,
                       CONCAT_WS(CHAR(10), c.hallazgos, c.evaluacion, c.plan) AS detalle, u.nombre AS autor
                FROM consulta c JOIN veterinario v ON v.id=c.veterinario_id JOIN usuario u ON u.id=v.usuario_id
                WHERE c.expediente_id=:record AND
                """ + CONSULTATION_SCOPE + """
                UNION ALL
                SELECT 'CONSULTATION_AMENDMENT', a.creado_en, a.motivo, a.contenido, u.nombre
                FROM consulta_enmienda a JOIN consulta c ON c.id=a.consulta_id
                JOIN veterinario v ON v.id=a.veterinario_id JOIN usuario u ON u.id=v.usuario_id
                WHERE c.expediente_id=:record AND
                """ + CONSULTATION_SCOPE + """
                UNION ALL
                SELECT CASE WHEN a.tipo='VACUNA' THEN 'VACCINE' ELSE 'DEWORMING' END, a.aplicado_en, p.nombre,
                       CONCAT_WS(' · ', l.codigo, CAST(a.proxima_fecha AS CHAR)), u.nombre
                FROM aplicacion a JOIN consulta c ON c.id=a.consulta_id JOIN producto p ON p.id=a.producto_id
                JOIN veterinario v ON v.id=a.veterinario_id JOIN usuario u ON u.id=v.usuario_id
                LEFT JOIN lote l ON l.id=a.lote_id WHERE c.expediente_id=:record AND
                """ + CONSULTATION_SCOPE + """
                UNION ALL
                SELECT 'PRESCRIPTION', rv.emitido_en, CONCAT('Receta #',r.id,' - V',rv.numero),rv.motivo_cambio,u.nombre
                FROM receta r JOIN receta_version rv ON rv.receta_id=r.id JOIN consulta c ON c.id=r.consulta_id
                JOIN veterinario v ON v.id=c.veterinario_id JOIN veterinario autor ON autor.id=rv.veterinario_id
                JOIN usuario u ON u.id=autor.usuario_id WHERE c.expediente_id=:record AND
                """ + CONSULTATION_SCOPE + """
                UNION ALL
                SELECT 'WEIGHT', w.medido_en, CONCAT(w.kg, ' kg'), w.contexto, u.nombre
                FROM mascota_peso w JOIN usuario u ON u.id=w.autor_id WHERE w.mascota_id=:pet
                UNION ALL
                SELECT 'LABORATORY',e.creado_en,CONCAT(s.nombre,' - Solicitud #',o.id),e.detalle,u.nombre
                FROM lab_evento e JOIN lab_solicitud o ON o.id=e.solicitud_id JOIN lab_estudio s ON s.id=o.estudio_id
                JOIN consulta c ON c.id=o.consulta_id JOIN veterinario v ON v.id=c.veterinario_id
                JOIN usuario u ON u.id=e.creado_por WHERE c.expediente_id=:record AND
                """ + CONSULTATION_SCOPE + """
                UNION ALL
                SELECT 'SURGERY',e.ocurrido_en,CONCAT(s.procedimiento,' - ',CASE e.tipo
                  WHEN 'CREATED' THEN 'Programación' WHEN 'RESCHEDULED' THEN 'Reprogramación'
                  WHEN 'PREOPERATIVE' THEN 'Evaluación preoperatoria' WHEN 'ANESTHESIA' THEN 'Anestesia'
                  WHEN 'REPORT' THEN 'Reporte quirúrgico' WHEN 'POSTOPERATIVE' THEN 'Seguimiento posoperatorio'
                  WHEN 'STATUS_CHANGED' THEN 'Cambio de estado' WHEN 'DOCUMENT_ADDED' THEN 'Documento'
                  ELSE 'Equipo quirúrgico' END),
                  JSON_UNQUOTE(COALESCE(JSON_EXTRACT(e.datos,'$.assessment'),JSON_EXTRACT(e.datos,'$.evolution'),
                    JSON_EXTRACT(e.datos,'$.outcome'),JSON_EXTRACT(e.datos,'$.reason'))),u.nombre
                FROM cirugia_evento e JOIN cirugia s ON s.id=e.cirugia_id JOIN consulta c ON c.id=s.consulta_id
                JOIN veterinario v ON v.id=c.veterinario_id JOIN usuario u ON u.id=e.creado_por
                WHERE c.expediente_id=:record AND
                """ + CONSULTATION_SCOPE + """
                UNION ALL
                SELECT 'HOSPITALIZATION',h.ingresado_en,CONCAT('Internamiento #',h.id),h.motivo,u.nombre
                FROM hospitalizacion h JOIN consulta c ON c.id=h.consulta_id
                JOIN veterinario v ON v.id=c.veterinario_id JOIN usuario u ON u.id=h.creado_por
                WHERE c.expediente_id=:record AND
                """ + CONSULTATION_SCOPE + """
                UNION ALL
                SELECT 'HOSPITALIZATION_MONITORING',m.ocurrido_en,CONCAT('Seguimiento de internamiento #',h.id),m.observaciones,u.nombre
                FROM hospitalizacion_monitorizacion m JOIN hospitalizacion h ON h.id=m.hospitalizacion_id
                JOIN consulta c ON c.id=h.consulta_id JOIN veterinario v ON v.id=c.veterinario_id
                JOIN usuario u ON u.id=m.creado_por WHERE c.expediente_id=:record AND
                """ + CONSULTATION_SCOPE + """
                UNION ALL
                SELECT 'HOSPITALIZATION_DISCHARGE',a.creado_en,CONCAT('Alta de internamiento #',h.id),a.resumen,u.nombre
                FROM hospitalizacion_alta a JOIN hospitalizacion h ON h.id=a.hospitalizacion_id
                JOIN consulta c ON c.id=h.consulta_id JOIN veterinario v ON v.id=c.veterinario_id
                JOIN usuario u ON u.id=a.creado_por WHERE c.expediente_id=:record AND
                """ + CONSULTATION_SCOPE + """
                ORDER BY fecha DESC
                """).params(Map.of("record", record, "pet", pet, "vet", vet, "actor", actor))
                .query((rs, n) -> new MedicalRecord.TimelineItem(rs.getString("tipo"), instant(rs, "fecha"),
                        rs.getString("titulo"), rs.getString("detalle"), rs.getString("autor"))).list();
    }

    List<MedicalAttachment> attachments(long record) {
        return db.sql("""
                SELECT a.id,a.nombre,a.tipo,OCTET_LENGTH(a.datos) AS bytes,a.creado_en,u.nombre AS profesional
                FROM expediente_adjunto a JOIN veterinario v ON v.id=a.veterinario_id
                JOIN usuario u ON u.id=v.usuario_id WHERE a.expediente_id=? ORDER BY a.id DESC
                """).param(record).query((rs, n) -> new MedicalAttachment(rs.getString("id"), rs.getString("nombre"),
                rs.getString("tipo"), rs.getInt("bytes"), instant(rs, "creado_en"), rs.getString("profesional"))).list();
    }

    void attach(long record, long vet, String name, String type, byte[] data) {
        db.sql("INSERT INTO expediente_adjunto (expediente_id,veterinario_id,nombre,tipo,datos) VALUES (?,?,?,?,?)")
                .params(record, vet, name, type, data).update();
    }

    MedicalAttachment.Download download(long record, long id) {
        return db.sql("SELECT nombre,datos FROM expediente_adjunto WHERE expediente_id=? AND id=?")
                .params(record, id).query((rs, n) -> new MedicalAttachment.Download(rs.getString(1), rs.getBytes(2)))
                .optional().orElseThrow(() -> new MedicalError(404, "Documento no encontrado."));
    }

    private static Instant instant(ResultSet rs, String field) throws SQLException {
        return rs.getObject(field, LocalDateTime.class).toInstant(ZoneOffset.UTC);
    }
}
