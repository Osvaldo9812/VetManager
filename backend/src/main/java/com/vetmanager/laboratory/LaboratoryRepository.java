package com.vetmanager.laboratory;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vetmanager.laboratory.LaboratoryDtos.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile("mysql")
class LaboratoryRepository {
    private static final String CLINICAL_ACCESS="""
            (v.usuario_id=:actor OR EXISTS(SELECT 1 FROM consulta_acceso ca
             WHERE ca.consulta_id=o.consulta_id AND ca.usuario_id=:actor AND ca.revocado_en IS NULL))
            """;
    private static final String ACCESS="("+CLINICAL_ACCESS+" OR o.asignado_id=:actor)";
    private static final String SUMMARY="""
            SELECT o.*,m.nombre AS paciente,m.archivado_en,e.nombre AS estudio,e.tipo_muestra_id,
             me.nombre AS metodo,l.nombre AS laboratorio,a.nombre AS asignado
            FROM lab_solicitud o JOIN consulta c ON c.id=o.consulta_id JOIN veterinario v ON v.id=c.veterinario_id
            JOIN mascota m ON m.id=o.mascota_id JOIN lab_estudio e ON e.id=o.estudio_id
            JOIN lab_metodo me ON me.id=o.metodo_id JOIN lab_laboratorio l ON l.id=o.laboratorio_id
            JOIN usuario a ON a.id=o.asignado_id
            """;
    private final JdbcClient db;
    private final ObjectMapper json;
    LaboratoryRepository(JdbcClient db,ObjectMapper json){this.db=db;this.json=json;}

    private String table(CatalogKind kind){
        return switch(kind){case LABORATORY->"lab_laboratorio";case METHOD->"lab_metodo";case SAMPLE_TYPE->"lab_tipo_muestra";};
    }
    List<Option> options(CatalogKind kind){return named(table(kind));}
    private List<Option> named(String table){
        return db.sql("SELECT id,nombre FROM "+table+" ORDER BY nombre,id")
                .query((rs,n)->new Option(rs.getString(1),rs.getString(2))).list();
    }
    List<Option> species(){return named("especie");}
    void catalog(long actor,CatalogKind kind,NameInput input){
        db.sql("INSERT INTO "+table(kind)+"(nombre,creado_por) VALUES (?,?)").params(input.name().strip(),actor).update();
    }
    List<Study> studies(){
        return db.sql("SELECT id,codigo,nombre,tipo_muestra_id FROM lab_estudio ORDER BY nombre,id")
                .query((rs,n)->new Study(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4))).list();
    }
    List<Test> tests(Long study){
        return db.sql("SELECT id,estudio_id,codigo,nombre FROM lab_prueba WHERE (:study IS NULL OR estudio_id=:study) ORDER BY id")
                .param("study",study,java.sql.Types.BIGINT).query((rs,n)->new Test(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4))).list();
    }
    void study(long actor,StudyInput input){
        db.sql("INSERT INTO lab_estudio(codigo,nombre,tipo_muestra_id,creado_por) VALUES (?,?,?,?)")
                .params(input.code(),input.name().strip(),input.sampleTypeId(),actor).update();
    }
    void lockStudy(long study){
        db.sql("SELECT id FROM lab_estudio WHERE id=? FOR UPDATE").param(study).query(Long.class).optional()
                .orElseThrow(()->new LaboratoryError(422,"Selecciona un estudio válido."));
    }
    void test(long actor,TestInput input){
        lockStudy(input.studyId());
        db.sql("INSERT INTO lab_prueba(estudio_id,codigo,nombre,creado_por) VALUES (?,?,?,?)")
                .params(input.studyId(),input.code(),input.name().strip(),actor).update();
    }
    Optional<Reference> reference(long test,long species,long method,long laboratory){
        return db.sql("""
                SELECT * FROM lab_referencia WHERE prueba_id=? AND especie_id=? AND metodo_id=? AND laboratorio_id=?
                ORDER BY version DESC LIMIT 1
                """).params(test,species,method,laboratory).query(this::referenceRow).optional();
    }
    List<Reference> references(){
        return db.sql("""
                SELECT r.* FROM lab_referencia r WHERE r.version=(SELECT MAX(n.version) FROM lab_referencia n
                WHERE n.prueba_id=r.prueba_id AND n.especie_id=r.especie_id AND n.metodo_id=r.metodo_id
                 AND n.laboratorio_id=r.laboratorio_id) ORDER BY r.id
                """).query(this::referenceRow).list();
    }
    void lockTest(long test){
        db.sql("SELECT id FROM lab_prueba WHERE id=? FOR UPDATE").param(test).query(Long.class).optional()
                .orElseThrow(()->new LaboratoryError(422,"Selecciona una prueba válida."));
    }
    void reference(long actor,ReferenceInput input){
        db.sql("""
                INSERT INTO lab_referencia(prueba_id,especie_id,metodo_id,laboratorio_id,version,unidad,minimo,maximo,texto,creado_por)
                VALUES (?,?,?,?,?,?,?,?,?,?)
                """).params(input.testId(),input.speciesId(),input.methodId(),input.laboratoryId(),input.expectedVersion()+1,
                        input.unit().strip(),input.lower(),input.upper(),input.text(),actor).update();
    }
    private Reference referenceRow(ResultSet rs,int row)throws SQLException{
        return new Reference(rs.getString("id"),rs.getString("prueba_id"),rs.getString("especie_id"),rs.getString("metodo_id"),
                rs.getString("laboratorio_id"),rs.getInt("version"),rs.getString("unidad"),rs.getBigDecimal("minimo"),
                rs.getBigDecimal("maximo"),rs.getString("texto"));
    }
    List<Option> staff(){
        return db.sql("""
                SELECT u.id,u.nombre FROM usuario u WHERE u.desactivado_en IS NULL AND EXISTS(
                  SELECT 1 FROM usuario_rol ur JOIN rol_permiso rp ON rp.rol_id=ur.rol_id
                  JOIN permiso p ON p.id=rp.permiso_id WHERE ur.usuario_id=u.id AND p.codigo='LAB_PROCESS')
                ORDER BY u.nombre,u.id
                """).query((rs,n)->new Option(rs.getString(1),rs.getString(2))).list();
    }
    List<Option> visits(long actor){
        return db.sql("""
                SELECT c.id,CONCAT(m.nombre,' · Consulta #',c.id) FROM consulta c JOIN mascota m ON m.id=c.mascota_id
                JOIN veterinario v ON v.id=c.veterinario_id WHERE v.usuario_id=? AND v.activo AND m.archivado_en IS NULL
                ORDER BY c.creado_en DESC,c.id DESC
                """).param(actor).query((rs,n)->new Option(rs.getString(1),rs.getString(2))).list();
    }
    Optional<Long> doctor(long actor,boolean lock){
        return db.sql("""
                SELECT id FROM veterinario WHERE usuario_id=? AND activo AND EXISTS(
                 SELECT 1 FROM usuario u WHERE u.id=veterinario.usuario_id AND u.desactivado_en IS NULL)
                AND EXISTS(SELECT 1 FROM usuario_rol ur JOIN rol r ON r.id=ur.rol_id
                 WHERE ur.usuario_id=veterinario.usuario_id AND r.codigo='VETERINARIAN')
                """+(lock?" FOR UPDATE":"")).param(actor).query(Long.class).optional();
    }
    record Patient(long pet,long species){}
    Patient patient(long consultation,long vet){
        return db.sql("""
                SELECT m.id,m.especie_id FROM consulta c JOIN mascota m ON m.id=c.mascota_id
                WHERE c.id=? AND c.veterinario_id=? AND m.archivado_en IS NULL FOR UPDATE
                """).params(consultation,vet).query((rs,n)->new Patient(rs.getLong(1),rs.getLong(2))).optional()
                .orElseThrow(()->new LaboratoryError(403,"Selecciona una consulta propia con paciente activo."));
    }
    long create(long actor,OrderInput input,Patient patient,long assigned,List<Test> tests){
        db.sql("""
                INSERT INTO lab_solicitud(consulta_id,mascota_id,especie_id,estudio_id,metodo_id,laboratorio_id,asignado_id,creado_por,motivo)
                VALUES (?,?,?,?,?,?,?,?,?)
                """).params(input.consultationId(),patient.pet(),patient.species(),input.studyId(),input.methodId(),input.laboratoryId(),
                        assigned,actor,input.reason().strip()).update();
        long id=lastId();
        for(Test test:tests)db.sql("INSERT INTO lab_solicitud_prueba(solicitud_id,prueba_id) VALUES (?,?)").params(id,Long.parseLong(test.id())).update();
        return id;
    }
    Summary summary(long id,long actor){
        return db.sql(SUMMARY+" WHERE o.id=:id AND "+ACCESS).param("id",id).param("actor",actor)
                .query(this::summaryRow).optional().orElseThrow(()->new LaboratoryError(404,"Solicitud no disponible."));
    }
    List<Summary> history(long actor,Long pet,State state,int page){
        return db.sql(SUMMARY+" WHERE "+ACCESS+"""
                AND (:pet IS NULL OR o.mascota_id=:pet) AND (:state IS NULL OR o.estado=:state)
                ORDER BY o.creado_en DESC,o.id DESC LIMIT 21 OFFSET :offset
                """).param("actor",actor).param("pet",pet,java.sql.Types.BIGINT)
                .param("state",state==null?null:state.name(),java.sql.Types.VARCHAR).param("offset",page*20).query(this::summaryRow).list();
    }
    record Root(long consultation,long species,long study,long method,long laboratory,long assigned,long owner){}
    Root root(long id){
        return db.sql("""
                SELECT o.*,v.usuario_id FROM lab_solicitud o JOIN consulta c ON c.id=o.consulta_id
                JOIN veterinario v ON v.id=c.veterinario_id WHERE o.id=?
                """).param(id).query((rs,n)->new Root(rs.getLong("consulta_id"),rs.getLong("especie_id"),rs.getLong("estudio_id"),
                        rs.getLong("metodo_id"),rs.getLong("laboratorio_id"),rs.getLong("asignado_id"),rs.getLong("usuario_id"))).single();
    }
    boolean clinicalAccess(long id,long actor){
        return db.sql("SELECT EXISTS(SELECT 1 FROM lab_solicitud o JOIN consulta c ON c.id=o.consulta_id JOIN veterinario v ON v.id=c.veterinario_id WHERE o.id=:id AND "+CLINICAL_ACCESS+")")
                .param("id",id).param("actor",actor).query(Boolean.class).single();
    }
    void lock(long id){db.sql("SELECT id FROM lab_solicitud WHERE id=? FOR UPDATE").param(id).query(Long.class).single();}
    void state(long id,State state){db.sql("UPDATE lab_solicitud SET estado=? WHERE id=?").params(state.name(),id).update();}
    List<Test> requestedTests(long id){
        return db.sql("""
                SELECT p.* FROM lab_prueba p JOIN lab_solicitud_prueba sp ON sp.prueba_id=p.id WHERE sp.solicitud_id=? ORDER BY p.id
                """).param(id).query((rs,n)->new Test(rs.getString("id"),rs.getString("estudio_id"),rs.getString("codigo"),rs.getString("nombre"))).list();
    }
    void sample(long actor,long id,SampleInput input){
        db.sql("INSERT INTO lab_muestra(solicitud_id,codigo,tipo_muestra_id,recolectado_en,observaciones,creado_por) VALUES (?,?,?,?,?,?)")
                .params(id,input.code().strip(),input.sampleTypeId(),utc(input.collectedAt()),input.notes(),actor).update();
    }
    List<Sample> samples(long id){
        return db.sql("""
                SELECT m.*,t.nombre AS tipo,u.nombre AS autor FROM lab_muestra m JOIN lab_tipo_muestra t ON t.id=m.tipo_muestra_id
                JOIN usuario u ON u.id=m.creado_por WHERE m.solicitud_id=? ORDER BY m.id DESC
                """).param(id).query((rs,n)->new Sample(rs.getString("id"),rs.getString("codigo"),rs.getString("tipo"),
                        instant(rs,"recolectado_en"),rs.getString("observaciones"),rs.getString("autor"),instant(rs,"creado_en"))).list();
    }
    int latestVersion(long id){return db.sql("SELECT COALESCE(MAX(version),0) FROM lab_resultado WHERE solicitud_id=?").param(id).query(Integer.class).single();}
    long result(long actor,long id,ResultInput input,List<Value> values){
        db.sql("""
                INSERT INTO lab_resultado(solicitud_id,version,observado_en,observaciones,motivo_correccion,creado_por)
                VALUES (?,?,?,?,?,?)
                """).params(id,input.expectedVersion()+1,utc(input.observedAt()),input.notes(),input.correctionReason(),actor).update();
        long result=lastId();
        for(Value value:values)db.sql("INSERT INTO lab_resultado_valor(resultado_id,prueba_id,valor,unidad,referencia) VALUES (?,?,?,?,?)")
                .params(result,Long.parseLong(value.testId()),value.value(),value.unit(),value.reference()==null?null:encode(value.reference())).update();
        return result;
    }
    List<Result> results(long id){
        return db.sql("""
                SELECT r.*,u.nombre AS autor FROM lab_resultado r JOIN usuario u ON u.id=r.creado_por
                WHERE r.solicitud_id=? ORDER BY r.version DESC
                """).param(id).query((rs,n)->new Result(rs.getString("id"),rs.getInt("version"),instant(rs,"observado_en"),
                        rs.getString("observaciones"),rs.getString("motivo_correccion"),rs.getString("autor"),instant(rs,"creado_en"),
                        values(rs.getLong("id")),review(rs.getLong("id")).orElse(null))).list();
    }
    private List<Value> values(long result){
        return db.sql("""
                SELECT v.*,p.nombre AS prueba FROM lab_resultado_valor v JOIN lab_prueba p ON p.id=v.prueba_id WHERE v.resultado_id=? ORDER BY p.id
                """).param(result).query((rs,n)->new Value(rs.getString("prueba_id"),rs.getString("prueba"),rs.getString("valor"),
                        rs.getString("unidad"),decodeReference(rs.getString("referencia")))).list();
    }
    Optional<Review> review(long result){
        return db.sql("""
                SELECT r.*,u.nombre FROM lab_revision r JOIN usuario u ON u.id=r.creado_por WHERE r.resultado_id=?
                """).param(result).query((rs,n)->new Review(ReviewDecision.valueOf(rs.getString("decision")),rs.getString("comentario"),
                        rs.getString("nombre"),instant(rs,"creado_en"))).optional();
    }
    void review(long actor,long result,long vet,ReviewInput input){
        db.sql("INSERT INTO lab_revision(resultado_id,decision,comentario,veterinario_id,creado_por) VALUES (?,?,?,?,?)")
                .params(result,input.decision().name(),input.comment().strip(),vet,actor).update();
    }
    long document(long actor,long id,String name,String type,byte[] bytes){
        db.sql("INSERT INTO lab_documento(solicitud_id,nombre,tipo,datos,creado_por) VALUES (?,?,?,?,?)").params(id,name,type,bytes,actor).update();
        return lastId();
    }
    List<Document> documents(long id){
        return db.sql("""
                SELECT d.id,d.nombre,OCTET_LENGTH(d.datos) AS bytes,u.nombre AS autor,d.creado_en FROM lab_documento d
                JOIN usuario u ON u.id=d.creado_por WHERE d.solicitud_id=? ORDER BY d.id DESC
                """).param(id).query((rs,n)->new Document(rs.getString("id"),rs.getString("nombre"),rs.getInt("bytes"),
                        rs.getString("autor"),instant(rs,"creado_en"))).list();
    }
    Download download(long id,long document){
        return db.sql("SELECT nombre,datos FROM lab_documento WHERE solicitud_id=? AND id=?").params(id,document)
                .query((rs,n)->new Download(rs.getString(1),rs.getBytes(2))).optional().orElseThrow(()->new LaboratoryError(404,"Documento no disponible."));
    }
    void event(long actor,long id,String type,String detail){
        db.sql("UPDATE lab_solicitud SET version=version+1 WHERE id=?").param(id).update();
        db.sql("INSERT INTO lab_evento(solicitud_id,tipo,detalle,creado_por) VALUES (?,?,?,?)").params(id,type,detail,actor).update();
    }
    List<Event> events(long id){
        return db.sql("""
                SELECT e.*,u.nombre FROM lab_evento e JOIN usuario u ON u.id=e.creado_por WHERE e.solicitud_id=? ORDER BY e.id DESC
                """).param(id).query((rs,n)->new Event(rs.getString("id"),rs.getString("tipo"),rs.getString("detalle"),rs.getString("nombre"),instant(rs,"creado_en"))).list();
    }
    private Summary summaryRow(ResultSet rs,int row)throws SQLException{
        return new Summary(rs.getString("id"),rs.getString("consulta_id"),rs.getString("mascota_id"),rs.getString("paciente"),
                rs.getString("estudio_id"),rs.getString("metodo_id"),rs.getString("laboratorio_id"),
                rs.getString("estudio"),rs.getString("metodo"),rs.getString("laboratorio"),rs.getString("asignado"),
                rs.getString("motivo"),State.valueOf(rs.getString("estado")),rs.getLong("version"),instant(rs,"creado_en"),
                rs.getString("especie_id"),rs.getString("tipo_muestra_id"),rs.getObject("archivado_en")==null);
    }
    private long lastId(){return db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();}
    private String encode(Object value){
        try{return json.writeValueAsString(value);}catch(JsonProcessingException ex){throw new IllegalStateException("No se pudo guardar la referencia.",ex);}
    }
    private Reference decodeReference(String value){
        if(value==null)return null;
        try{return json.readValue(value,Reference.class);}catch(JsonProcessingException ex){throw new IllegalStateException("No se pudo leer la referencia.",ex);}
    }
    private static Instant instant(ResultSet rs,String field)throws SQLException{
        return rs.getObject(field,LocalDateTime.class).toInstant(ZoneOffset.UTC);
    }
    private static LocalDateTime utc(Instant value){return LocalDateTime.ofInstant(value,ZoneOffset.UTC);}
}
