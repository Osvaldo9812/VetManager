package com.vetmanager.billing;
import java.sql.*;import java.time.*;import java.util.*;
import com.fasterxml.jackson.databind.*;import com.vetmanager.billing.BillingDtos.*;
import org.springframework.context.annotation.Profile;import org.springframework.jdbc.core.simple.JdbcClient;import org.springframework.stereotype.Repository;
@Repository @Profile("mysql")
class BillingRepository{
 long branch(long invoice){return db.sql("SELECT v.sucursal_id FROM comprobante_fiscal c JOIN venta v ON v.id=c.venta_id WHERE c.id=?").param(invoice).query(Long.class).single();}
 private final JdbcClient db;private final ObjectMapper json;BillingRepository(JdbcClient db,ObjectMapper json){this.db=db;this.json=json;}
 Issuer issuer(){return db.sql("SELECT * FROM fiscal_emisor WHERE id=1").query((r,n)->new Issuer(fiscal(r),r.getLong("version"))).optional().orElse(null);}
 void issuer(long actor,IssuerInput input){
  var current=issuer();if(current==null){if(input.expectedVersion()!=0)throw conflict();db.sql("INSERT INTO fiscal_emisor(id,rfc,nombre,codigo_postal,regimen,actualizado_por) VALUES (1,?,?,?,?,?)")
   .params(input.fiscal().rfc(),input.fiscal().name().strip(),input.fiscal().postalCode(),input.fiscal().regime(),actor).update();}
  else{int rows=db.sql("UPDATE fiscal_emisor SET rfc=?,nombre=?,codigo_postal=?,regimen=?,version=version+1,actualizado_por=?,actualizado_en=UTC_TIMESTAMP(6) WHERE id=1 AND version=?")
   .params(input.fiscal().rfc(),input.fiscal().name().strip(),input.fiscal().postalCode(),input.fiscal().regime(),actor,input.expectedVersion()).update();if(rows!=1)throw conflict();}
 }
 void lockIssuer(){db.sql("SELECT id FROM fiscal_guardia WHERE id=1 FOR UPDATE").query(Long.class).optional();}
 List<Client> clients(String q,int page){return db.sql("SELECT * FROM fiscal_cliente WHERE nombre LIKE ? ESCAPE '!' OR rfc LIKE ? ESCAPE '!' ORDER BY id DESC LIMIT 21 OFFSET ?")
  .params(pattern(q),pattern(q),page*20).query(this::clientRow).list();}
 Client client(long id){return db.sql("SELECT * FROM fiscal_cliente WHERE id=?").param(id).query(this::clientRow).optional().orElseThrow(()->new BillingError(404,"FISCAL_CLIENT_NOT_FOUND","Perfil fiscal no encontrado."));}
 void lockClient(long id){db.sql("SELECT id FROM fiscal_cliente WHERE id=? FOR UPDATE").param(id).query(Long.class).optional().orElseThrow(()->new BillingError(404,"FISCAL_CLIENT_NOT_FOUND","Perfil fiscal no encontrado."));}
 long client(long actor,Long id,ProfileInput input){
  if(db.sql("SELECT id FROM propietario WHERE id=? AND archivado_en IS NULL").param(input.ownerId()).query(Long.class).optional().isEmpty())throw new BillingError(422,"FISCAL_OWNER","El propietario debe estar activo.");
  var f=input.fiscal();
  if(id==null){db.sql("INSERT INTO fiscal_cliente(propietario_id,rfc,nombre,codigo_postal,regimen,uso_cfdi,correo,activo,creado_por,actualizado_por) VALUES (?,?,?,?,?,?,?,?,?,?)")
   .params(input.ownerId(),f.rfc(),f.name().strip(),f.postalCode(),f.regime(),input.usage(),blank(input.email()),input.active(),actor,actor).update();return last();}
  Client before=client(id);if(!before.ownerId().equals(Long.toString(input.ownerId())))throw new BillingError(422,"FISCAL_OWNER_FIXED","El propietario del perfil fiscal se conserva.");
  int rows=db.sql("UPDATE fiscal_cliente SET rfc=?,nombre=?,codigo_postal=?,regimen=?,uso_cfdi=?,correo=?,activo=?,version=version+1,actualizado_por=?,actualizado_en=UTC_TIMESTAMP(6) WHERE id=? AND version=?")
   .params(f.rfc(),f.name().strip(),f.postalCode(),f.regime(),input.usage(),blank(input.email()),input.active(),actor,id,input.expectedVersion()).update();if(rows!=1)throw conflict();return id;
 }
 private Client clientRow(ResultSet r,int n)throws SQLException{return new Client(r.getString("id"),r.getString("propietario_id"),fiscal(r),r.getString("uso_cfdi"),r.getString("correo"),r.getBoolean("activo"),r.getLong("version"));}
 private FiscalData fiscal(ResultSet r)throws SQLException{return new FiscalData(r.getString("rfc"),r.getString("nombre"),r.getString("codigo_postal"),r.getString("regimen"));}
 List<Invoice> invoices(String state,int page){return db.sql("SELECT c.* FROM comprobante_fiscal c JOIN venta v ON v.id=c.venta_id WHERE v.sucursal_id=? AND (?='' OR c.estado=?) ORDER BY c.id DESC LIMIT 21 OFFSET ?").params(com.vetmanager.branches.BranchScope.id(),state,state,page*20).query(this::invoiceRow).list();}
 Invoice invoice(long id){return db.sql("SELECT c.* FROM comprobante_fiscal c JOIN venta v ON v.id=c.venta_id WHERE c.id=? AND v.sucursal_id=?").params(id,com.vetmanager.branches.BranchScope.id()).query(this::invoiceRow).optional().orElseThrow(()->new BillingError(404,"FISCAL_NOT_FOUND","Comprobante no encontrado."));}
 private Invoice invoiceRow(ResultSet r,int n)throws SQLException{return new Invoice(r.getString("id"),r.getString("venta_id"),r.getString("cliente_id"),r.getString("ambiente"),r.getString("proveedor"),r.getString("estado"),r.getString("clave_externa"),r.getString("uuid_cfdi"),r.getString("referencia_proveedor"),r.getLong("version"),instant(r,"creado_en"),instant(r,"actualizado_en"));}
 void lock(long id){db.sql("SELECT id FROM comprobante_fiscal WHERE id=? FOR UPDATE").param(id).query(Long.class).optional().orElseThrow(()->new BillingError(404,"FISCAL_NOT_FOUND","Comprobante no encontrado."));}
 long invoice(long actor,long sale,long client,String environment,String provider,JsonNode snapshot,String hash){
  db.sql("INSERT INTO comprobante_fiscal(venta_id,cliente_id,ambiente,proveedor,estado,clave_externa,instantanea,huella,creado_por) VALUES (?,?,?,?,'DRAFT',?,?,?,?)")
   .params(sale,client,environment,provider,UUID.randomUUID().toString(),encode(snapshot),hash,actor).update();return last();
 }
 JsonNode snapshot(long id){return decode(db.sql("SELECT instantanea FROM comprobante_fiscal WHERE id=?").param(id).query(String.class).single());}
 record Replay(long invoice,long actor,String type,String hash){}
 Optional<Replay> operation(UUID key){return db.sql("SELECT comprobante_id,creado_por,tipo,huella FROM fiscal_operacion WHERE id=?").param(key.toString()).query((r,n)->new Replay(r.getLong(1),r.getLong(2),r.getString(3),r.getString(4))).optional();}
 void operation(UUID key,long invoice,long actor,String type,String hash,JsonNode data,boolean create){
  db.sql("INSERT INTO fiscal_operacion(id,comprobante_id,tipo,huella,creado_por,estado,datos,finalizada_en) VALUES (?,?,?,?,?,?,?,?)")
   .params(key.toString(),invoice,type,hash,actor,create?"SUCCEEDED":"QUEUED",encode(data),create?LocalDateTime.now(ZoneOffset.UTC):null).update();
 }
 boolean busy(long id){return db.sql("SELECT COUNT(*) FROM fiscal_operacion WHERE comprobante_id=? AND estado IN ('QUEUED','RUNNING')").param(id).query(Integer.class).single()>0;}
 void state(long id,String state){db.sql("UPDATE comprobante_fiscal SET estado=?,version=version+1,actualizado_en=UTC_TIMESTAMP(6) WHERE id=?").params(state,id).update();}
 List<Operation> operations(long id){return db.sql("SELECT o.*,u.nombre AS actor FROM fiscal_operacion o JOIN usuario u ON u.id=o.creado_por WHERE comprobante_id=? ORDER BY creada_en,id").param(id)
  .query((r,n)->new Operation(r.getString("id"),r.getString("tipo"),r.getString("estado"),r.getString("codigo"),r.getString("actor"),instant(r,"creada_en"),instant(r,"finalizada_en"))).list();}
 List<Document> documents(long id){return db.sql("SELECT id,tipo,sha256,creado_en FROM fiscal_documento WHERE comprobante_id=? ORDER BY id").param(id).query((r,n)->new Document(r.getString(1),r.getString(2),r.getString(3),instant(r,"creado_en"))).list();}
 record Stored(byte[] bytes,String type,String hash){}
 Stored document(long invoice,long doc){return db.sql("SELECT contenido,tipo,sha256 FROM fiscal_documento WHERE id=? AND comprobante_id=?").params(doc,invoice).query((r,n)->new Stored(r.getBytes(1),r.getString(2),r.getString(3))).optional().orElseThrow(()->new BillingError(404,"FISCAL_DOCUMENT_NOT_FOUND","Documento no encontrado."));}
 void document(long invoice,String operation,String type,byte[] bytes,String hash){db.sql("INSERT INTO fiscal_documento(comprobante_id,operacion_id,tipo,contenido,sha256) VALUES (?,?,?,?,?)").params(invoice,operation,type,bytes,hash).update();}
 void event(Long actor,String resource,long id,String type,String code,Object data){db.sql("INSERT INTO fiscal_evento(recurso,recurso_id,tipo,codigo,creado_por,datos) VALUES (?,?,?,?,?,?)").params(resource,id,type,code,actor,encode(data)).update();}
 List<Event> events(long id){return db.sql("SELECT e.*,u.nombre AS actor FROM fiscal_evento e LEFT JOIN usuario u ON u.id=e.creado_por WHERE recurso='INVOICE' AND recurso_id=? ORDER BY e.id").param(id)
  .query((r,n)->new Event(r.getString("id"),r.getString("tipo"),r.getString("codigo"),r.getString("actor"),instant(r,"creado_en"),decode(r.getString("datos")))).list();}
 record Job(String id,long invoice,long actor,String type,JsonNode data){}
 Job claim(){
  var id=db.sql("SELECT id FROM fiscal_operacion WHERE estado='QUEUED' ORDER BY creada_en,id LIMIT 1 FOR UPDATE SKIP LOCKED").query(String.class).optional();if(id.isEmpty())return null;
  Job job=job(id.get());lock(job.invoice());db.sql("UPDATE fiscal_operacion SET estado='RUNNING',iniciada_en=UTC_TIMESTAMP(6) WHERE id=?").param(job.id()).update();
  if(!job.type().equals("STATUS"))state(job.invoice(),"PROCESSING");return job;
 }
 Job job(String id){return db.sql("SELECT id,comprobante_id,creado_por,tipo,datos FROM fiscal_operacion WHERE id=?").param(id).query((r,n)->new Job(r.getString(1),r.getLong(2),r.getLong(3),r.getString(4),decode(r.getString(5)))).single();}
 boolean running(String id){return db.sql("SELECT estado FROM fiscal_operacion WHERE id=? FOR UPDATE").param(id).query(String.class).single().equals("RUNNING");}
 void complete(String id,String state,String code){db.sql("UPDATE fiscal_operacion SET estado=?,codigo=?,finalizada_en=UTC_TIMESTAMP(6) WHERE id=?").params(state,code,id).update();}
 void result(long invoice,String state,String uuid,String reference){
  db.sql("UPDATE comprobante_fiscal SET estado=?,uuid_cfdi=COALESCE(?,uuid_cfdi),referencia_proveedor=COALESCE(?,referencia_proveedor),version=version+1,actualizado_en=UTC_TIMESTAMP(6) WHERE id=?").params(state,uuid,reference,invoice).update();
 }
 void expire(){
  var jobs=db.sql("SELECT id FROM fiscal_operacion WHERE estado='RUNNING' AND iniciada_en<DATE_SUB(UTC_TIMESTAMP(6),INTERVAL 10 MINUTE) FOR UPDATE SKIP LOCKED").query(String.class).list();
  for(String id:jobs){Job job=job(id);lock(job.invoice());complete(id,"UNCERTAIN","WORKER_LEASE_EXPIRED");state(job.invoice(),Set.of("TEST_CANCELLED","CANCELLED","VOID").contains(job.data().path("previousState").asText())?job.data().path("previousState").asText():"UNKNOWN");event(job.actor(),"INVOICE",job.invoice(),"UNCERTAIN","WORKER_LEASE_EXPIRED",Map.of("operationId",id));}
 }
 String encode(Object data){try{return json.writeValueAsString(data);}catch(com.fasterxml.jackson.core.JsonProcessingException e){throw new IllegalStateException("No se pudo guardar el dato fiscal.",e);}}
 private JsonNode decode(String data){try{return json.readTree(data);}catch(com.fasterxml.jackson.core.JsonProcessingException e){throw new IllegalStateException("No se pudo leer el dato fiscal.",e);}}
 private static String blank(String s){return s==null||s.isBlank()?null:s.strip();}
 private String pattern(String q){return "%"+q.strip().replace("!","!!").replace("%","!%").replace("_","!_")+"%";}
 private long last(){return db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();}
 private static Instant instant(ResultSet r,String key)throws SQLException{LocalDateTime value=r.getObject(key,LocalDateTime.class);return value==null?null:value.toInstant(ZoneOffset.UTC);}
 private static BillingError conflict(){return new BillingError(409,"FISCAL_VERSION","Los datos fiscales cambiaron. Recarga y revisa.");}
}
