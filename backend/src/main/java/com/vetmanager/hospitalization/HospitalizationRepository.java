package com.vetmanager.hospitalization;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import com.vetmanager.hospitalization.HospitalizationDtos.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile("mysql")
class HospitalizationRepository {
    private static final String ACCESS="""
            (v.usuario_id=:actor OR EXISTS(SELECT 1 FROM consulta_acceso ca
              WHERE ca.consulta_id=h.consulta_id AND ca.usuario_id=:actor AND ca.revocado_en IS NULL))
            """;
    private static final String SUMMARY="""
            SELECT h.*,m.nombre AS paciente,u.nombre AS profesional,s.jaula_id,j.codigo AS jaula
            FROM hospitalizacion h JOIN mascota m ON m.id=h.mascota_id
            JOIN veterinario v ON v.id=h.veterinario_id JOIN usuario u ON u.id=v.usuario_id
            LEFT JOIN hospitalizacion_estancia s ON s.hospitalizacion_actual=h.id
            LEFT JOIN jaula j ON j.id=s.jaula_id
            """;
    private final JdbcClient db;
    HospitalizationRepository(JdbcClient db) { this.db=db; }

    List<Kennel> kennels() {
        return db.sql("""
                SELECT j.id,j.codigo,j.descripcion,j.activa,
                  EXISTS(SELECT 1 FROM hospitalizacion_estancia s WHERE s.jaula_ocupada=j.id) AS ocupada
                FROM jaula j ORDER BY j.codigo,j.id
                """).query((rs,n)->new Kennel(rs.getString(1),rs.getString(2),rs.getString(3),rs.getBoolean(4),rs.getBoolean(5))).list();
    }

    void addKennel(long actor,KennelInput input) {
        db.sql("INSERT INTO jaula(codigo,descripcion,creado_por,actualizado_por) VALUES (?,?,?,?)")
                .params(input.code().strip(),input.description().strip(),actor,actor).update();
    }

    void lockKennel(long id) {
        db.sql("SELECT id FROM jaula WHERE id=? FOR UPDATE").param(id).query(Long.class).optional()
                .orElseThrow(()->new HospitalizationError(404,"Jaula no encontrada."));
    }

    Kennel kennel(long id) {
        return kennels().stream().filter(kennel->kennel.id().equals(Long.toString(id))).findFirst()
                .orElseThrow(()->new HospitalizationError(404,"Jaula no encontrada."));
    }

    void kennelStatus(long actor,long id,boolean active) {
        db.sql("UPDATE jaula SET activa=?,actualizado_por=? WHERE id=?").params(active,actor,id).update();
    }

    List<Visit> visits(long actor) {
        return db.sql("""
                SELECT c.id,m.nombre,u.nombre FROM consulta c JOIN mascota m ON m.id=c.mascota_id
                JOIN veterinario v ON v.id=c.veterinario_id JOIN usuario u ON u.id=v.usuario_id
                WHERE v.usuario_id=? AND v.activo AND u.desactivado_en IS NULL AND m.archivado_en IS NULL
                  AND EXISTS(SELECT 1 FROM usuario_rol ur JOIN rol r ON r.id=ur.rol_id
                    WHERE ur.usuario_id=u.id AND r.codigo='VETERINARIAN')
                  AND NOT EXISTS(SELECT 1 FROM hospitalizacion h WHERE h.paciente_activo=m.id)
                ORDER BY c.creado_en DESC,c.id DESC
                """).param(actor).query((rs,n)->new Visit(rs.getString(1),rs.getString(2),rs.getString(3))).list();
    }

    record AdmissionVisit(long pet,long vet) {}
    AdmissionVisit admissionVisit(long consultation,long actor) {
        lockProfessional(actor);
        return db.sql("""
                SELECT c.mascota_id,c.veterinario_id FROM consulta c JOIN mascota m ON m.id=c.mascota_id
                JOIN veterinario v ON v.id=c.veterinario_id
                WHERE c.id=? AND v.usuario_id=? AND m.archivado_en IS NULL FOR UPDATE
                """).params(consultation,actor).query((rs,n)->new AdmissionVisit(rs.getLong(1),rs.getLong(2))).optional()
                .orElseThrow(()->new HospitalizationError(403,"Selecciona una consulta propia con paciente activo."));
    }

    void lockProfessional(long actor) {
        db.sql("""
                SELECT v.id FROM veterinario v JOIN usuario u ON u.id=v.usuario_id
                WHERE v.usuario_id=? AND v.activo AND u.desactivado_en IS NULL AND EXISTS(
                  SELECT 1 FROM usuario_rol ur JOIN rol r ON r.id=ur.rol_id
                  WHERE ur.usuario_id=u.id AND r.codigo='VETERINARIAN') FOR UPDATE
                """).param(actor).query(Long.class).optional()
                .orElseThrow(()->new HospitalizationError(403,"Se requiere un perfil veterinario activo."));
    }

    boolean responsible(long id,long actor) {
        return db.sql("""
                SELECT EXISTS(SELECT 1 FROM hospitalizacion h JOIN veterinario v ON v.id=h.veterinario_id
                 JOIN usuario u ON u.id=v.usuario_id WHERE h.id=? AND v.usuario_id=? AND v.activo
                 AND u.desactivado_en IS NULL AND EXISTS(SELECT 1 FROM usuario_rol ur JOIN rol r ON r.id=ur.rol_id
                    WHERE ur.usuario_id=u.id AND r.codigo='VETERINARIAN'))
                """).params(id,actor).query(Boolean.class).single();
    }

    Summary summary(long id,long actor,boolean activeOnly) {
        return db.sql(SUMMARY+" WHERE h.id=:id AND "+ACCESS+" AND (:activeOnly=FALSE OR h.alta_en IS NULL)")
                .param("id",id).param("actor",actor).param("activeOnly",activeOnly)
                .query(this::summaryRow).optional().orElseThrow(()->new HospitalizationError(404,"Hospitalización no disponible."));
    }

    List<Summary> history(long actor,Long pet,State state,int page,boolean activeOnly) {
        return db.sql(SUMMARY+" WHERE "+ACCESS+"""
                AND (:pet IS NULL OR h.mascota_id=:pet)
                AND (:activeOnly=FALSE OR h.alta_en IS NULL)
                AND (:state='ALL' OR (:state='ACTIVE' AND h.alta_en IS NULL) OR (:state='DISCHARGED' AND h.alta_en IS NOT NULL))
                ORDER BY h.ingresado_en DESC,h.id DESC LIMIT 21 OFFSET :offset
                """).param("actor",actor).param("pet",pet,java.sql.Types.BIGINT).param("state",state.name())
                .param("offset",page*20).param("activeOnly",activeOnly).query(this::summaryRow).list();
    }

    void lockHospitalization(long id) {
        db.sql("SELECT id FROM hospitalizacion WHERE id=? FOR UPDATE").param(id).query(Long.class).optional()
                .orElseThrow(()->new HospitalizationError(404,"Hospitalización no disponible."));
    }

    long admit(long actor,Admission input,AdmissionVisit visit,Instant time) {
        db.sql("""
                INSERT INTO hospitalizacion(consulta_id,mascota_id,veterinario_id,motivo,ingresado_en,creado_por)
                VALUES (?,?,?,?,?,?)
                """).params(input.consultationId(),visit.pet(),visit.vet(),input.reason().strip(),utc(time),actor).update();
        long id=db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();
        stay(actor,id,input.kennelId(),time);
        return id;
    }

    void stay(long actor,long id,long kennel,Instant time) {
        db.sql("INSERT INTO hospitalizacion_estancia(hospitalizacion_id,jaula_id,inicio,creado_por) VALUES (?,?,?,?)")
                .params(id,kennel,utc(time),actor).update();
    }

    void endStay(long id,Instant time) {
        int rows=db.sql("UPDATE hospitalizacion_estancia SET fin=? WHERE hospitalizacion_actual=?")
                .params(utc(time),id).update();
        if (rows!=1) throw new HospitalizationError(409,"La estancia actual cambió. Recarga la hospitalización.");
    }

    List<HospitalizationStay> stays(long id) {
        return db.sql("""
                SELECT s.id,s.jaula_id,j.codigo,s.inicio,s.fin,u.nombre FROM hospitalizacion_estancia s
                JOIN jaula j ON j.id=s.jaula_id JOIN usuario u ON u.id=s.creado_por
                WHERE s.hospitalizacion_id=? ORDER BY s.inicio DESC,s.id DESC
                """).param(id).query((rs,n)->new HospitalizationStay(rs.getString(1),rs.getString(2),rs.getString(3),
                        instant(rs,"inicio"),instant(rs,"fin"),rs.getString(6))).list();
    }

    void monitor(long actor,long id,Monitoring input,long pet) {
        db.sql("""
                INSERT INTO hospitalizacion_monitorizacion(hospitalizacion_id,ocurrido_en,creado_por,peso,temperatura,
                frecuencia_cardiaca,frecuencia_respiratoria,observaciones) VALUES (?,?,?,?,?,?,?,?)
                """).params(id,utc(input.occurredAt()),actor,input.weight(),input.temperature(),input.heartRate(),
                        input.respiratoryRate(),input.notes().strip()).update();
        if (input.weight()!=null) {
            db.sql("INSERT INTO mascota_peso(mascota_id,autor_id,kg,medido_en,contexto) VALUES (?,?,?,?,?)")
                    .params(pet,actor,input.weight(),utc(input.occurredAt()),"Hospitalización #"+id).update();
        }
    }

    List<HospitalizationMonitoring> monitoring(long id) {
        return db.sql("""
                SELECT m.*,u.nombre FROM hospitalizacion_monitorizacion m JOIN usuario u ON u.id=m.creado_por
                WHERE m.hospitalizacion_id=? ORDER BY m.ocurrido_en DESC,m.id DESC
                """).param(id).query((rs,n)->new HospitalizationMonitoring(rs.getString("id"),instant(rs,"ocurrido_en"),
                        instant(rs,"creado_en"),rs.getString("nombre"),rs.getBigDecimal("peso"),rs.getBigDecimal("temperatura"),
                        rs.getObject("frecuencia_cardiaca",Integer.class),rs.getObject("frecuencia_respiratoria",Integer.class),
                        rs.getString("observaciones"))).list();
    }

    void feed(long actor,long id,Feeding input) {
        db.sql("""
                INSERT INTO hospitalizacion_alimentacion(hospitalizacion_id,ocurrido_en,creado_por,alimento,cantidad,unidad,
                tolerancia,observaciones) VALUES (?,?,?,?,?,?,?,?)
                """).params(id,utc(input.occurredAt()),actor,input.food().strip(),input.amount(),input.unit().strip(),
                        input.tolerance().strip(),input.notes()).update();
    }

    List<FeedingRecord> feeding(long id) {
        return db.sql("""
                SELECT f.*,u.nombre FROM hospitalizacion_alimentacion f JOIN usuario u ON u.id=f.creado_por
                WHERE f.hospitalizacion_id=? ORDER BY f.ocurrido_en DESC,f.id DESC
                """).param(id).query((rs,n)->new FeedingRecord(rs.getString("id"),instant(rs,"ocurrido_en"),
                        instant(rs,"creado_en"),rs.getString("nombre"),rs.getString("alimento"),rs.getBigDecimal("cantidad"),
                        rs.getString("unidad"),rs.getString("tolerancia"),rs.getString("observaciones"))).list();
    }

    List<Order> orders(long consultation) {
        return db.sql("""
                SELECT i.*,rv.numero FROM receta_indicacion i JOIN receta_version rv ON rv.id=i.version_id
                JOIN receta r ON r.id=rv.receta_id WHERE r.consulta_id=?
                AND rv.numero=(SELECT MAX(n.numero) FROM receta_version n WHERE n.receta_id=r.id)
                ORDER BY r.id,i.orden
                """).param(consultation).query((rs,n)->new Order(rs.getString("id"),rs.getString("medicamento"),
                        rs.getBigDecimal("dosis"),rs.getString("unidad"),rs.getString("via"),rs.getString("frecuencia"),
                        rs.getString("duracion_instruccion"),rs.getInt("numero"))).list();
    }

    Order lockOrder(long consultation,long item) {
        long prescription=db.sql("""
                SELECT rv.receta_id FROM receta_indicacion i JOIN receta_version rv ON rv.id=i.version_id
                JOIN receta r ON r.id=rv.receta_id WHERE i.id=? AND r.consulta_id=?
                """).params(item,consultation).query(Long.class).optional()
                .orElseThrow(()->new HospitalizationError(422,"Selecciona una indicación de receta de esta consulta."));
        db.sql("SELECT id FROM receta WHERE id=? FOR UPDATE").param(prescription).query(Long.class).single();
        return orders(consultation).stream().filter(order->order.id().equals(Long.toString(item))).findFirst()
                .orElseThrow(()->new HospitalizationError(409,"La receta tiene una versión más reciente. Recarga las indicaciones."));
    }

    void medication(long actor,long id,Medication input,Order order) {
        db.sql("""
                INSERT INTO hospitalizacion_medicacion(hospitalizacion_id,indicacion_id,ocurrido_en,creado_por,
                medicamento,dosis,unidad,via,observaciones) VALUES (?,?,?,?,?,?,?,?,?)
                """).params(id,input.prescriptionItemId(),utc(input.occurredAt()),actor,order.medicine(),input.dose(),
                        order.unit(),order.route(),input.notes()).update();
    }

    List<MedicationAdministration> medication(long id) {
        return db.sql("""
                SELECT a.*,u.nombre FROM hospitalizacion_medicacion a JOIN usuario u ON u.id=a.creado_por
                WHERE a.hospitalizacion_id=? ORDER BY a.ocurrido_en DESC,a.id DESC
                """).param(id).query((rs,n)->new MedicationAdministration(rs.getString("id"),rs.getString("indicacion_id"),
                        instant(rs,"ocurrido_en"),instant(rs,"creado_en"),rs.getString("nombre"),rs.getString("medicamento"),
                        rs.getBigDecimal("dosis"),rs.getString("unidad"),rs.getString("via"),rs.getString("observaciones"))).list();
    }

    void discharge(long actor,long id,long vet,Instant now,Discharge input) {
        db.sql("""
                INSERT INTO hospitalizacion_alta(hospitalizacion_id,veterinario_id,creado_por,creado_en,condicion,resumen,indicaciones,seguimiento)
                VALUES (?,?,?,?,?,?,?,?)
                """).params(id,vet,actor,utc(now),input.condition().strip(),input.summary().strip(),
                        input.instructions().strip(),input.followUpDate()).update();
        db.sql("UPDATE hospitalizacion SET alta_en=? WHERE id=?").params(utc(now),id).update();
        endStay(id,now);
    }

    long veterinarian(long id) {
        return db.sql("SELECT veterinario_id FROM hospitalizacion WHERE id=?").param(id).query(Long.class).single();
    }

    Optional<DischargeRecord> discharge(long id) {
        return db.sql("""
                SELECT a.*,u.nombre AS profesional,autor.nombre AS actor FROM hospitalizacion_alta a
                JOIN veterinario v ON v.id=a.veterinario_id JOIN usuario u ON u.id=v.usuario_id
                JOIN usuario autor ON autor.id=a.creado_por WHERE a.hospitalizacion_id=?
                """).param(id).query((rs,n)->new DischargeRecord(instant(rs,"creado_en"),rs.getString("profesional"),
                        rs.getString("actor"),rs.getString("condicion"),rs.getString("resumen"),rs.getString("indicaciones"),
                        rs.getObject("seguimiento",LocalDate.class))).optional();
    }

    private Summary summaryRow(ResultSet rs,int row) throws SQLException {
        return new Summary(rs.getString("id"),rs.getString("consulta_id"),rs.getString("mascota_id"),rs.getString("paciente"),
                rs.getString("profesional"),rs.getString("motivo"),instant(rs,"ingresado_en"),instant(rs,"alta_en"),
                rs.getString("jaula_id"),rs.getString("jaula"));
    }
    private static Instant instant(ResultSet rs,String field) throws SQLException {
        LocalDateTime value=rs.getObject(field,LocalDateTime.class);
        return value==null?null:value.toInstant(ZoneOffset.UTC);
    }
    private static LocalDateTime utc(Instant value) { return LocalDateTime.ofInstant(value,ZoneOffset.UTC); }
}
