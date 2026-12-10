package com.vetmanager.medical;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vetmanager.medical.Prescription.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile("mysql")
class PrescriptionRepository {
    private static final String ACCESS = """
            (v.usuario_id=:actor OR EXISTS(SELECT 1 FROM consulta_acceso ca
            WHERE ca.consulta_id=c.id AND ca.usuario_id=:actor AND ca.revocado_en IS NULL))
            """;
    private final JdbcClient db;
    private final ObjectMapper json;

    PrescriptionRepository(JdbcClient db, ObjectMapper json) {
        this.db=db;
        this.json=json;
    }

    ClinicSettings settings(boolean lock) {
        return db.sql("SELECT nombre,direccion,contacto,version FROM clinica_receta WHERE id=1" + (lock ? " FOR UPDATE" : ""))
                .query((rs,n) -> new ClinicSettings(new Clinic(rs.getString(1),rs.getString(2),rs.getString(3)),rs.getLong(4)))
                .optional().orElse(new ClinicSettings(null,-1));
    }

    void settings(long actor, ClinicInput input) {
        if (input.version()==-1) {
            db.sql("INSERT INTO clinica_receta(id,nombre,direccion,contacto,actualizado_por) VALUES (1,?,?,?,?)")
                    .params(input.clinic().name().strip(),input.clinic().address().strip(),input.clinic().contact().strip(),actor).update();
        } else {
            int changed=db.sql("""
                    UPDATE clinica_receta SET nombre=?,direccion=?,contacto=?,version=version+1,actualizado_por=?
                    WHERE id=1 AND version=?
                    """).params(input.clinic().name().strip(),input.clinic().address().strip(),input.clinic().contact().strip(),
                            actor,input.version()).update();
            if (changed!=1) throw new MedicalError(409,"La configuración cambió. Recárgala antes de guardar.");
        }
    }

    Optional<Professional> professional(long actor, boolean lock) {
        return db.sql("""
                SELECT u.nombre,v.registro_profesional FROM veterinario v JOIN usuario u ON u.id=v.usuario_id
                WHERE v.usuario_id=? AND v.activo AND u.desactivado_en IS NULL AND EXISTS(
                  SELECT 1 FROM usuario_rol ur JOIN rol r ON r.id=ur.rol_id
                  WHERE ur.usuario_id=u.id AND r.codigo='VETERINARIAN')
                """ + (lock ? " FOR UPDATE" : "")).param(actor)
                .query((rs,n) -> new Professional(rs.getString(1),rs.getString(2))).optional();
    }

    void profile(long actor, String registration) {
        db.sql("UPDATE veterinario SET registro_profesional=?,actualizado_por=? WHERE usuario_id=?")
                .params(registration.strip(),actor,actor).update();
    }

    List<Visit> visits(long actor) {
        return db.sql("""
                SELECT c.id,m.nombre,u.nombre FROM consulta c JOIN mascota m ON m.id=c.mascota_id
                JOIN veterinario v ON v.id=c.veterinario_id JOIN usuario u ON u.id=v.usuario_id
                WHERE v.usuario_id=? AND m.archivado_en IS NULL AND v.activo
                ORDER BY c.creado_en DESC,c.id DESC
                """).param(actor).query((rs,n) -> new Visit(rs.getString(1),rs.getString(2),rs.getString(3))).list();
    }

    record VisitInfo(long vet, long pet, String patient, String code, String species, String owner) {}
    VisitInfo lockVisit(long id,long actor) {
        return db.sql("""
                SELECT c.veterinario_id,m.id,m.nombre,m.codigo,e.nombre,
                       CONCAT(p.nombre,' ',p.apellidos) AS propietario
                FROM consulta c JOIN veterinario v ON v.id=c.veterinario_id JOIN mascota m ON m.id=c.mascota_id
                JOIN especie e ON e.id=m.especie_id
                LEFT JOIN responsabilidad r ON r.mascota_id=m.id AND r.hasta IS NULL
                LEFT JOIN propietario p ON p.id=r.propietario_id
                WHERE c.id=? AND v.usuario_id=? AND m.archivado_en IS NULL AND v.activo FOR UPDATE
                """).params(id,actor).query((rs,n) -> new VisitInfo(rs.getLong(1),rs.getLong(2),rs.getString(3),
                        rs.getString(4),rs.getString(5),rs.getString(6))).optional()
                .orElseThrow(() -> new MedicalError(403,"Solo el responsable activo puede emitir recetas para este paciente."));
    }

    long create(long actor,long consultation) {
        db.sql("INSERT INTO receta(consulta_id,creado_por) VALUES (?,?)").params(consultation,actor).update();
        return lastId();
    }

    long consultation(long id) {
        return db.sql("SELECT consulta_id FROM receta WHERE id=?").param(id).query(Long.class).optional()
                .orElseThrow(() -> new MedicalError(404,"Receta no encontrada."));
    }

    int lockLatest(long id) {
        db.sql("SELECT id FROM receta WHERE id=? FOR UPDATE").param(id).query(Long.class).optional()
                .orElseThrow(() -> new MedicalError(404,"Receta no encontrada."));
        return db.sql("SELECT MAX(numero) FROM receta_version WHERE receta_id=?").param(id).query(Integer.class).single();
    }

    void insertVersion(long actor,long vet,Prescription prescription,byte[] pdf) {
        db.sql("""
                INSERT INTO receta_version(receta_id,numero,veterinario_id,creado_por,emitido_en,motivo_cambio,instantanea,pdf)
                VALUES (:id,:number,:vet,:actor,:date,:reason,:snapshot,:pdf)
                """).param("id",Long.parseLong(prescription.id())).param("number",prescription.version()).param("vet",vet)
                .param("actor",actor).param("date",LocalDateTime.ofInstant(prescription.issuedAt(),ZoneOffset.UTC))
                .param("reason",prescription.correctionReason(),java.sql.Types.VARCHAR)
                .param("snapshot",encode(prescription.snapshot())).param("pdf",pdf).update();
        long version=lastId();
        db.sql("INSERT INTO receta_tratamiento(version_id,indicaciones) VALUES (?,?)")
                .params(version,prescription.treatment().instructions()).update();
        int order=0;
        for (PrescriptionItem item:prescription.items()) {
            db.sql("""
                    INSERT INTO receta_indicacion(version_id,orden,medicamento,dosis,unidad,via,frecuencia,duracion_instruccion,
                    inicio,fin,indicaciones) VALUES (?,?,?,?,?,?,?,?,?,?,?)
                    """).params(version,++order,item.medicine(),item.dose(),item.unit(),item.route(),item.schedule().frequency(),
                    item.schedule().duration(),item.schedule().startsOn(),item.schedule().endsOn(),item.instructions()).update();
        }
    }

    List<Summary> history(long actor,Long pet,int page) {
        return db.sql("""
                SELECT r.id,r.consulta_id,rv.numero,rv.emitido_en,rv.instantanea
                FROM receta r JOIN consulta c ON c.id=r.consulta_id JOIN veterinario v ON v.id=c.veterinario_id
                JOIN receta_version rv ON rv.receta_id=r.id
                WHERE rv.numero=(SELECT MAX(n.numero) FROM receta_version n WHERE n.receta_id=r.id) AND
                """ + ACCESS + """
                AND (:pet IS NULL OR c.mascota_id=:pet) ORDER BY rv.emitido_en DESC,r.id DESC LIMIT 21 OFFSET :offset
                """).param("actor",actor).param("pet",pet,java.sql.Types.BIGINT).param("offset",page*20)
                .query((rs,n) -> {
                    Snapshot snapshot=decode(rs.getString("instantanea"));
                    return new Summary(rs.getString("id"),rs.getString("consulta_id"),snapshot.patient(),
                            snapshot.veterinarian().name(),rs.getInt("numero"),instant(rs,"emitido_en"));
                }).list();
    }

    record VersionData(long rowId,long consultation,int number,Instant issuedAt,String reason,Snapshot snapshot) {}
    VersionData version(long id,Integer number,long actor) {
        return db.sql("""
                SELECT rv.*,r.consulta_id FROM receta r JOIN consulta c ON c.id=r.consulta_id
                JOIN veterinario v ON v.id=c.veterinario_id JOIN receta_version rv ON rv.receta_id=r.id
                WHERE r.id=:id AND
                """ + ACCESS + """
                AND rv.numero=COALESCE(:number,(SELECT MAX(n.numero) FROM receta_version n WHERE n.receta_id=r.id))
                """).param("id",id).param("number",number,java.sql.Types.INTEGER).param("actor",actor)
                .query((rs,n) -> new VersionData(rs.getLong("id"),rs.getLong("consulta_id"),rs.getInt("numero"),
                        instant(rs,"emitido_en"),rs.getString("motivo_cambio"),decode(rs.getString("instantanea")))).optional()
                .orElseThrow(() -> new MedicalError(404,"Receta no disponible."));
    }

    List<PrescriptionItem> items(long version) {
        return db.sql("""
                SELECT medicamento,dosis,unidad,via,frecuencia,duracion_instruccion,inicio,fin,indicaciones
                FROM receta_indicacion WHERE version_id=? ORDER BY orden
                """).param(version).query((rs,n) -> new PrescriptionItem(rs.getString(1),rs.getBigDecimal(2),
                        rs.getString(3),rs.getString(4),new TreatmentSchedule(rs.getString(5),rs.getString(6),
                        rs.getObject(7,LocalDate.class),rs.getObject(8,LocalDate.class)),rs.getString(9))).list();
    }

    Treatment treatment(long version) {
        return db.sql("SELECT indicaciones FROM receta_tratamiento WHERE version_id=?").param(version)
                .query((rs,n) -> new Treatment(rs.getString(1))).single();
    }

    byte[] pdf(long version) {
        return db.sql("SELECT pdf FROM receta_version WHERE id=?").param(version).query(byte[].class).single();
    }

    private long lastId() { return db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single(); }

    private String encode(Snapshot value) {
        try { return json.writeValueAsString(value); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("No se pudo conservar la receta.",ex); }
    }

    private Snapshot decode(String value) {
        try { return json.readValue(value,Snapshot.class); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("No se pudo leer la receta.",ex); }
    }

    private static Instant instant(ResultSet rs,String field) throws SQLException {
        return rs.getObject(field,LocalDateTime.class).toInstant(ZoneOffset.UTC);
    }
}
