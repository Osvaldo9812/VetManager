package com.vetmanager.surgery;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vetmanager.surgery.SurgeryDtos.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile("mysql")
class SurgeryRepository {
    private static final String ACCESS="""
            (v.usuario_id=:actor OR EXISTS(SELECT 1 FROM cirugia_equipo e
                WHERE e.cirugia_id=s.id AND e.usuario_id=:actor AND e.revocado_en IS NULL)
             OR EXISTS(SELECT 1 FROM consulta_acceso ca
                WHERE ca.consulta_id=s.consulta_id AND ca.usuario_id=:actor AND ca.revocado_en IS NULL))
            """;
    private static final String SUMMARY="""
            SELECT s.*,m.nombre AS paciente,m.archivado_en,u.nombre AS profesional FROM cirugia s
            JOIN mascota m ON m.id=s.mascota_id JOIN veterinario v ON v.id=s.veterinario_id
            JOIN usuario u ON u.id=v.usuario_id
            """;
    private final JdbcClient db;
    private final ObjectMapper json;
    SurgeryRepository(JdbcClient db,ObjectMapper json){this.db=db;this.json=json;}

    List<Visit> visits(long actor){
        return db.sql("""
                SELECT c.id,m.nombre,u.nombre FROM consulta c JOIN mascota m ON m.id=c.mascota_id
                JOIN veterinario v ON v.id=c.veterinario_id JOIN usuario u ON u.id=v.usuario_id
                WHERE v.usuario_id=? AND v.activo AND m.archivado_en IS NULL
                ORDER BY c.creado_en DESC,c.id DESC
                """).param(actor).query((rs,n)->new Visit(rs.getString(1),rs.getString(2),rs.getString(3))).list();
    }

    List<Staff> staff(){
        return db.sql("""
                SELECT u.id,u.nombre FROM usuario u WHERE u.desactivado_en IS NULL AND EXISTS(
                  SELECT 1 FROM usuario_rol ur JOIN rol_permiso rp ON rp.rol_id=ur.rol_id
                  JOIN permiso p ON p.id=rp.permiso_id WHERE ur.usuario_id=u.id
                  AND p.codigo IN ('SURGERY_WRITE','SURGERY_CARE')) ORDER BY u.nombre,u.id
                """).query((rs,n)->new Staff(rs.getString(1),rs.getString(2))).list();
    }

    boolean doctor(long actor){
        return db.sql("""
                SELECT EXISTS(SELECT 1 FROM veterinario v JOIN usuario u ON u.id=v.usuario_id
                 WHERE v.usuario_id=? AND v.activo AND u.desactivado_en IS NULL AND EXISTS(
                  SELECT 1 FROM usuario_rol ur JOIN rol r ON r.id=ur.rol_id
                  WHERE ur.usuario_id=u.id AND r.codigo='VETERINARIAN'))
                """).param(actor).query(Boolean.class).single();
    }

    long lockDoctor(long actor){
        return db.sql("""
                SELECT id FROM veterinario WHERE usuario_id=? AND activo AND EXISTS(
                  SELECT 1 FROM usuario u WHERE u.id=veterinario.usuario_id AND u.desactivado_en IS NULL)
                  AND EXISTS(SELECT 1 FROM usuario_rol ur JOIN rol r ON r.id=ur.rol_id
                    WHERE ur.usuario_id=veterinario.usuario_id AND r.codigo='VETERINARIAN') FOR UPDATE
                """).param(actor).query(Long.class).optional().orElseThrow(()->new SurgeryError(403,"Se requiere un perfil veterinario activo."));
    }

    long lockVisit(long consultation,long vet){
        return db.sql("""
                SELECT c.mascota_id FROM consulta c JOIN mascota m ON m.id=c.mascota_id
                WHERE c.id=? AND c.veterinario_id=? AND m.archivado_en IS NULL FOR UPDATE
                """).params(consultation,vet).query(Long.class).optional()
                .orElseThrow(()->new SurgeryError(403,"Selecciona una consulta propia con paciente activo."));
    }

    boolean owner(long id,long actor){
        return db.sql("""
                SELECT EXISTS(SELECT 1 FROM cirugia s JOIN veterinario v ON v.id=s.veterinario_id
                WHERE s.id=? AND v.usuario_id=?)
                """).params(id,actor).query(Boolean.class).single();
    }

    Summary summary(long id,long actor){
        return db.sql(SUMMARY+" WHERE s.id=:id AND "+ACCESS).param("id",id).param("actor",actor)
                .query(this::summaryRow).optional().orElseThrow(()->new SurgeryError(404,"Cirugía no disponible."));
    }

    List<Summary> history(long actor,Long pet,State state,int page){
        return db.sql(SUMMARY+" WHERE "+ACCESS+"""
                AND (:pet IS NULL OR s.mascota_id=:pet) AND (:state IS NULL OR s.estado=:state)
                ORDER BY s.inicio_programado DESC,s.id DESC LIMIT 21 OFFSET :offset
                """).param("actor",actor).param("pet",pet,java.sql.Types.BIGINT)
                .param("state",state==null?null:state.name(),java.sql.Types.VARCHAR).param("offset",page*20)
                .query(this::summaryRow).list();
    }

    void lock(long id){
        db.sql("SELECT id FROM cirugia WHERE id=? FOR UPDATE").param(id).query(Long.class).optional()
                .orElseThrow(()->new SurgeryError(404,"Cirugía no disponible."));
    }

    boolean overlaps(long vet,Instant from,Instant until,Long excluded){
        return db.sql("""
                SELECT EXISTS(SELECT 1 FROM cirugia WHERE veterinario_id=:vet
                  AND estado IN ('SCHEDULED','IN_PROGRESS') AND inicio_programado<:until AND fin_programado>:from
                  AND (:excluded IS NULL OR id<>:excluded))
                """).param("vet",vet).param("from",utc(from)).param("until",utc(until))
                .param("excluded",excluded,java.sql.Types.BIGINT).query(Boolean.class).single();
    }

    long create(long actor,long vet,long pet,Plan input,Instant end){
        db.sql("""
                INSERT INTO cirugia(consulta_id,mascota_id,veterinario_id,procedimiento,inicio_programado,fin_programado,creado_por)
                VALUES (?,?,?,?,?,?,?)
                """).params(input.consultationId(),pet,vet,input.procedure().strip(),utc(input.startsAt()),utc(end),actor).update();
        return db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();
    }

    void schedule(long id,Instant start,Instant end){
        db.sql("UPDATE cirugia SET inicio_programado=?,fin_programado=? WHERE id=?").params(utc(start),utc(end),id).update();
    }

    void state(long id,State next,Instant now){
        db.sql("""
                UPDATE cirugia SET estado=?,iniciado_en=CASE WHEN ?='IN_PROGRESS' THEN ? ELSE iniciado_en END,
                terminado_en=CASE WHEN ? IN ('COMPLETED','CANCELLED') THEN ? ELSE terminado_en END WHERE id=?
                """).params(next.name(),next.name(),utc(now),next.name(),utc(now),id).update();
    }

    void event(long actor,long id,String type,Instant occurredAt,Object data){
        db.sql("UPDATE cirugia SET version=version+1 WHERE id=?").param(id).update();
        db.sql("INSERT INTO cirugia_evento(cirugia_id,tipo,ocurrido_en,creado_por,datos) VALUES (?,?,?,?,?)")
                .params(id,type,utc(occurredAt),actor,encode(data)).update();
    }

    Optional<JsonNode> latest(long id,String type){
        return db.sql("SELECT datos FROM cirugia_evento WHERE cirugia_id=? AND tipo=? ORDER BY id DESC LIMIT 1")
                .params(id,type).query((rs,n)->decode(rs.getString(1))).optional();
    }

    List<Event> events(long id){
        return db.sql("""
                SELECT e.*,u.nombre FROM cirugia_evento e JOIN usuario u ON u.id=e.creado_por
                WHERE e.cirugia_id=? ORDER BY e.id DESC
                """).param(id).query((rs,n)->new Event(rs.getString("id"),rs.getString("tipo"),instant(rs,"ocurrido_en"),
                        instant(rs,"creado_en"),rs.getString("nombre"),decode(rs.getString("datos")))).list();
    }

    List<SurgicalTeamMember> team(long id){
        return db.sql("""
                SELECT e.*,u.nombre,a.nombre AS asignador,r.nombre AS revocador FROM cirugia_equipo e
                JOIN usuario u ON u.id=e.usuario_id JOIN usuario a ON a.id=e.asignado_por
                LEFT JOIN usuario r ON r.id=e.revocado_por WHERE e.cirugia_id=? ORDER BY e.id DESC
                """).param(id).query((rs,n)->new SurgicalTeamMember(rs.getString("id"),rs.getString("usuario_id"),
                        rs.getString("nombre"),rs.getString("funcion"),rs.getString("asignador"),instant(rs,"asignado_en"),
                        rs.getString("revocador"),instant(rs,"revocado_en"))).list();
    }

    void assign(long actor,long id,Assign input){
        db.sql("INSERT INTO cirugia_equipo(cirugia_id,usuario_id,funcion,asignado_por) VALUES (?,?,?,?)")
                .params(id,input.userId(),input.role().strip(),actor).update();
    }

    void revoke(long actor,long id,long member){
        int rows=db.sql("UPDATE cirugia_equipo SET revocado_en=UTC_TIMESTAMP(6),revocado_por=? WHERE id=? AND cirugia_id=? AND revocado_en IS NULL")
                .params(actor,member,id).update();
        if(rows!=1)throw new SurgeryError(409,"La asignación ya cambió.");
    }

    boolean hasConsent(long id){
        return db.sql("SELECT EXISTS(SELECT 1 FROM cirugia_documento WHERE cirugia_id=? AND categoria='CONSENT')")
                .param(id).query(Boolean.class).single();
    }

    long attach(long actor,long id,String category,String name,String type,byte[] bytes,String signedBy,Instant signedAt){
        db.sql("""
                INSERT INTO cirugia_documento(cirugia_id,categoria,nombre,tipo,datos,firmado_por,firmado_en,creado_por)
                VALUES (:surgery,:category,:name,:type,:bytes,:signedBy,:signedAt,:actor)
                """).param("surgery",id).param("category",category).param("name",name).param("type",type).param("bytes",bytes)
                .param("signedBy",signedBy,java.sql.Types.VARCHAR)
                .param("signedAt",signedAt==null?null:utc(signedAt),java.sql.Types.TIMESTAMP).param("actor",actor).update();
        return db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();
    }

    List<Document> attachments(long id){
        return db.sql("""
                SELECT d.id,d.nombre,d.tipo,OCTET_LENGTH(d.datos),u.nombre,d.creado_en
                FROM cirugia_documento d JOIN usuario u ON u.id=d.creado_por
                WHERE d.cirugia_id=? AND d.categoria='ATTACHMENT' ORDER BY d.id DESC
                """).param(id).query((rs,n)->new Document(rs.getString(1),rs.getString(2),rs.getString(3),rs.getInt(4),
                        rs.getString(5),instant(rs,"creado_en"))).list();
    }

    List<ConsentDocument> consents(long id){
        return db.sql("""
                SELECT d.*,OCTET_LENGTH(d.datos) AS bytes,u.nombre AS autor
                FROM cirugia_documento d JOIN usuario u ON u.id=d.creado_por
                WHERE d.cirugia_id=? AND d.categoria='CONSENT' ORDER BY d.id DESC
                """).param(id).query((rs,n)->new ConsentDocument(rs.getString("id"),rs.getString("nombre"),rs.getInt("bytes"),
                        rs.getString("firmado_por"),instant(rs,"firmado_en"),rs.getString("autor"),instant(rs,"creado_en"))).list();
    }

    Download download(long id,long document){
        return db.sql("SELECT nombre,datos FROM cirugia_documento WHERE cirugia_id=? AND id=?")
                .params(id,document).query((rs,n)->new Download(rs.getString(1),rs.getBytes(2))).optional()
                .orElseThrow(()->new SurgeryError(404,"Documento no disponible."));
    }

    private Summary summaryRow(ResultSet rs,int row)throws SQLException{
        return new Summary(rs.getString("id"),rs.getString("consulta_id"),rs.getString("mascota_id"),rs.getString("paciente"),
                rs.getString("profesional"),rs.getString("procedimiento"),
                new SurgerySchedule(instant(rs,"inicio_programado"),instant(rs,"fin_programado")),
                State.valueOf(rs.getString("estado")),instant(rs,"iniciado_en"),instant(rs,"terminado_en"),
                rs.getLong("version"),rs.getObject("archivado_en")==null);
    }
    private String encode(Object data){
        try{return json.writeValueAsString(data);}
        catch(JsonProcessingException ex){throw new IllegalStateException("No se pudo registrar el evento quirúrgico.",ex);}
    }
    private JsonNode decode(String data){
        try{return json.readTree(data);}
        catch(JsonProcessingException ex){throw new IllegalStateException("No se pudo leer el evento quirúrgico.",ex);}
    }
    private static Instant instant(ResultSet rs,String field)throws SQLException{
        LocalDateTime value=rs.getObject(field,LocalDateTime.class);return value==null?null:value.toInstant(ZoneOffset.UTC);
    }
    private static LocalDateTime utc(Instant value){return LocalDateTime.ofInstant(value,ZoneOffset.UTC);}
}
