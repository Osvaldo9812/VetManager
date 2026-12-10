package com.vetmanager.notifications;

import java.sql.*;import java.time.*;import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vetmanager.branches.BranchScope;
import static com.vetmanager.notifications.NotificationModels.*;
import org.springframework.context.annotation.Profile;import org.springframework.jdbc.core.simple.JdbcClient;import org.springframework.stereotype.Repository;

@Repository @Profile("mysql")
class NotificationRepository {
 private final JdbcClient db;private final ObjectMapper json;
 NotificationRepository(JdbcClient db,ObjectMapper json){this.db=db;this.json=json;}
 public Instant now(){return db.sql("SELECT UTC_TIMESTAMP(6)").query((r,n)->r.getObject(1,LocalDateTime.class).toInstant(ZoneOffset.UTC)).single();}
 public JdbcClient.StatementSpec sql(String query){return db.sql(query);}
 static LocalDateTime utc(Instant time){return LocalDateTime.ofInstant(time,ZoneOffset.UTC);}
 static Instant instant(ResultSet r,String key)throws SQLException{var t=r.getObject(key,LocalDateTime.class);return t==null?null:t.toInstant(ZoneOffset.UTC);}
 void audit(long branch,Long actor,String action,Long entity,Object data){try{db.sql("INSERT INTO notificacion_auditoria(sucursal_id,actor_id,accion,entidad_id,datos) VALUES (?,?,?,?,?)").params(branch,actor,action,entity,json.writeValueAsString(data)).update();}catch(com.fasterxml.jackson.core.JsonProcessingException e){throw new IllegalStateException(e);}}
 void defaults(long branch){for(Kind type:Kind.values())for(Channel channel:Channel.values())db.sql("INSERT IGNORE INTO notificacion_regla(sucursal_id,tipo,canal,asunto,cuerpo) VALUES (?,?,?,?,?)").params(branch,type.name(),channel.name(),NotificationTemplates.title(type),"{clinic}: "+NotificationTemplates.title(type)+" para {date} {time}. Consulte con la clínica para confirmar los detalles.").update();}
 List<Rule> rules(long branch){return db.sql("SELECT * FROM notificacion_regla WHERE sucursal_id=? ORDER BY tipo,canal").param(branch).query((r,n)->new Rule(Kind.valueOf(r.getString("tipo")),Channel.valueOf(r.getString("canal")),r.getBoolean("activa"),r.getInt("anticipacion_minutos"),r.getString("asunto"),r.getString("cuerpo"),r.getLong("version"))).list();}
 List<Long> activeBranches(){return db.sql("SELECT id FROM sucursal WHERE activo=TRUE ORDER BY id").query(Long.class).list();}
 String clinic(long branch){return db.sql("SELECT nombre FROM sucursal WHERE id=? AND activo=TRUE").param(branch).query(String.class).optional().orElseThrow(()->new NotificationError(409,"La sucursal está inactiva."));}
 boolean userAllowed(long branch,long user){return db.sql("""
  SELECT EXISTS(SELECT 1 FROM usuario u JOIN sucursal s ON s.id=:branch WHERE u.id=:user AND u.desactivado_en IS NULL AND s.activo=TRUE
   AND EXISTS(SELECT 1 FROM usuario_rol ur JOIN rol_permiso rp ON rp.rol_id=ur.rol_id JOIN permiso p ON p.id=rp.permiso_id WHERE ur.usuario_id=u.id AND p.codigo='NOTIFICATIONS_READ')
   AND (EXISTS(SELECT 1 FROM usuario_rol ur JOIN rol_permiso rp ON rp.rol_id=ur.rol_id JOIN permiso p ON p.id=rp.permiso_id WHERE ur.usuario_id=u.id AND p.codigo='BRANCH_ALL')
    OR EXISTS(SELECT 1 FROM usuario_sucursal a WHERE a.usuario_id=u.id AND a.sucursal_id=s.id AND a.permitido=TRUE)
    OR (s.id=1 AND NOT EXISTS(SELECT 1 FROM usuario_sucursal a WHERE a.usuario_id=u.id))))
  """).param("branch",branch).param("user",user).query(Boolean.class).single();}
 boolean clinicalUserAllowed(long branch,long user,Kind type){String permission=switch(type){case APPOINTMENT->"AGENDA_READ";case VACCINE,DEWORMING->"PREVENTIVE_READ";case FOLLOW_UP->"CONSULTATION_WRITE";case HOSPITALIZATION->"HOSPITALIZATION_READ";default->"INVENTORY_READ";};return userAllowed(branch,user)&&db.sql("SELECT EXISTS(SELECT 1 FROM usuario_rol ur JOIN rol_permiso rp ON rp.rol_id=ur.rol_id JOIN permiso p ON p.id=rp.permiso_id WHERE ur.usuario_id=? AND p.codigo=?)").params(user,permission).query(Boolean.class).single();}
 List<Long> stockUsers(long branch){return db.sql("SELECT DISTINCT u.id FROM usuario u JOIN usuario_rol ur ON ur.usuario_id=u.id JOIN rol_permiso rp ON rp.rol_id=ur.rol_id JOIN permiso p ON p.id=rp.permiso_id WHERE p.codigo='INVENTORY_READ' AND u.desactivado_en IS NULL ORDER BY u.id").query(Long.class).list().stream().filter(u->userAllowed(branch,u)).toList();}
 Optional<Preference> preference(long branch,String target,Kind type,Channel channel){return db.sql("SELECT * FROM notificacion_preferencia WHERE sucursal_id=? AND destinatario=? AND tipo=? AND canal=?").params(branch,target,type.name(),channel.name()).query((r,n)->new Preference(type,channel,r.getBoolean("habilitada"),r.getString("destino"),r.getString("consentimiento"))).optional();}
 List<Preference> preferences(long branch,String target){return db.sql("SELECT * FROM notificacion_preferencia WHERE sucursal_id=? AND destinatario=? ORDER BY tipo,canal").params(branch,target).query((r,n)->new Preference(Kind.valueOf(r.getString("tipo")),Channel.valueOf(r.getString("canal")),r.getBoolean("habilitada"),r.getString("destino"),r.getString("consentimiento"))).list();}
 String ownerContact(long owner,Channel channel){return db.sql("SELECT "+(channel==Channel.EMAIL?"correo":"telefono")+" FROM propietario WHERE id=? AND archivado_en IS NULL").param(owner).query((r,n)->r.getString(1)==null?"":channel==Channel.WHATSAPP?"+"+r.getString(1):r.getString(1)).optional().orElse("");}
 boolean emailAuthorized(long branch){return db.sql("SELECT email_autorizado FROM notificacion_autorizacion WHERE sucursal_id=?").param(branch).query(Boolean.class).optional().orElse(false);}
 List<Notice> notices(long actor,boolean history,int page,String state){return db.sql("""
  SELECT * FROM notificacion WHERE sucursal_id=:branch AND (:history OR usuario_id=:actor AND canal='INTERNAL' AND estado='CREATED')
   AND (:state='' OR estado=:state) ORDER BY id DESC LIMIT 26 OFFSET :offset
  """).param("branch",BranchScope.id()).param("history",history).param("actor",actor).param("state",state).param("offset",page*25).query((r,n)->new Notice(r.getString("id"),r.getString("origen_id"),Kind.valueOf(r.getString("tipo")),Channel.valueOf(r.getString("canal")),history?r.getString("destinatario"):"Mi cuenta",r.getString("asunto"),r.getString("cuerpo"),r.getString("estado"),r.getInt("intentos"),r.getString("codigo"),instant(r,"programada_en"),instant(r,"creado_en"),instant(r,"leida_en"))).list();}
 List<Map<String,Object>> attempts(long id){return db.sql("SELECT numero,resultado,codigo,creado_en FROM notificacion_intento WHERE notificacion_id=? ORDER BY id").param(id).query().listOfRows();}
 List<Source> sources(long branch,Rule rule,Instant now,ZoneId zone){
  String sql=switch(rule.type()){
   case APPOINTMENT->"SELECT x.id,CAST(x.inicio AS CHAR) stamp,x.inicio event_at,(SELECT r.propietario_id FROM responsabilidad r WHERE r.vigente=m.id) owner_id,v.usuario_id user_id FROM cita x JOIN veterinario v ON v.id=x.veterinario_id AND v.activo=TRUE JOIN mascota m ON m.id=x.mascota_id WHERE x.sucursal_id=:branch AND x.estado IN ('PENDING','CONFIRMED') AND m.archivado_en IS NULL AND x.inicio>=:now AND x.inicio<=:until";
   case VACCINE,DEWORMING->"SELECT x.id,CAST(x.proxima_fecha AS CHAR) stamp,CAST(CONCAT(x.proxima_fecha,' 12:00:00') AS DATETIME) event_at,(SELECT r.propietario_id FROM responsabilidad r WHERE r.vigente=m.id) owner_id,v.usuario_id user_id FROM aplicacion x JOIN consulta c ON c.id=x.consulta_id JOIN mascota m ON m.id=c.mascota_id JOIN veterinario v ON v.id=x.veterinario_id AND v.activo=TRUE WHERE x.sucursal_id=:branch AND x.tipo=:preventive AND x.proxima_fecha BETWEEN :today AND :dayUntil AND m.archivado_en IS NULL AND NOT EXISTS(SELECT 1 FROM aplicacion a WHERE a.seguimiento_de_id=x.id)";
   case FOLLOW_UP->"SELECT x.id,CAST(x.programado_en AS CHAR) stamp,x.programado_en event_at,(SELECT r.propietario_id FROM responsabilidad r WHERE r.vigente=m.id) owner_id,v.usuario_id user_id FROM notificacion_seguimiento x JOIN consulta c ON c.id=x.consulta_id JOIN mascota m ON m.id=c.mascota_id JOIN veterinario v ON v.id=c.veterinario_id AND v.activo=TRUE WHERE c.sucursal_id=:branch AND x.completado_en IS NULL AND m.archivado_en IS NULL AND x.programado_en>=:now AND x.programado_en<=:until";
   case HOSPITALIZATION->"SELECT x.id,CAST(:today AS CHAR) stamp,:now event_at,NULL owner_id,v.usuario_id user_id FROM hospitalizacion x JOIN consulta c ON c.id=x.consulta_id JOIN veterinario v ON v.id=x.veterinario_id AND v.activo=TRUE WHERE c.sucursal_id=:branch AND x.alta_en IS NULL AND COALESCE((SELECT MAX(m.ocurrido_en) FROM hospitalizacion_monitorizacion m WHERE m.hospitalizacion_id=x.id),x.ingresado_en)<=:threshold";
   case LOW_STOCK->"SELECT p.id,CAST(:today AS CHAR) stamp,:now event_at,NULL owner_id,NULL user_id FROM producto p LEFT JOIN lote l ON l.producto_id=p.id AND l.tipo IN ('PROPIO','SIN_LOTE') LEFT JOIN existencia e ON e.lote_id=l.id AND e.sucursal_id=:branch WHERE p.archivado_en IS NULL GROUP BY p.id,p.minimo HAVING COALESCE(SUM(CASE WHEN l.caduca_en IS NULL OR l.caduca_en>=:today THEN e.cantidad ELSE 0 END),0)<p.minimo";
   case EXPIRY->"SELECT l.id,CAST(:today AS CHAR) stamp,:now event_at,NULL owner_id,NULL user_id FROM lote l JOIN existencia e ON e.lote_id=l.id JOIN producto p ON p.id=l.producto_id WHERE e.sucursal_id=:branch AND e.cantidad>0 AND l.caduca_en<=:dayUntil AND p.archivado_en IS NULL";
  };
  String query="SELECT q.* FROM ("+sql+") q WHERE NOT EXISTS(SELECT 1 FROM notificacion_generada g WHERE g.sucursal_id=:branch AND g.tipo=:type AND g.canal=:channel AND g.origen_id=q.id AND g.marca=q.stamp) ORDER BY q.event_at,q.id LIMIT 100";
  return db.sql(query).params(sourceParams(branch,rule,now,zone)).query((r,n)->{
   Instant at=instant(r,"event_at");if(rule.type()==Kind.VACCINE||rule.type()==Kind.DEWORMING)at=LocalDate.parse(r.getString("stamp")).atTime(9,0).atZone(zone).toInstant();
   return new Source(r.getLong("id"),r.getString("stamp"),at,r.getObject("owner_id",Long.class),r.getObject("user_id",Long.class));}).list();
 }
 Map<String,Object> sourceParams(long branch,Rule rule,Instant now,ZoneId zone){return Map.of("branch",branch,"type",rule.type().name(),"channel",rule.channel().name(),"now",utc(now),"until",utc(now.plusSeconds(rule.leadMinutes()*60L)),"today",now.atZone(zone).toLocalDate(),"dayUntil",now.plusSeconds(rule.leadMinutes()*60L).atZone(zone).toLocalDate(),"threshold",utc(now.minusSeconds(rule.leadMinutes()*60L)),"preventive",rule.type()==Kind.VACCINE?"VACUNA":"DESPARASITACION");}
 boolean sourceValid(Job job,Instant now,ZoneId zone){
  // Same source predicate without the generation marker, checked again immediately before dispatch.
  String sql=switch(job.type()){
   case APPOINTMENT->"SELECT CAST(x.inicio AS CHAR) stamp,(SELECT r.propietario_id FROM responsabilidad r WHERE r.vigente=m.id) owner_id,v.usuario_id user_id FROM cita x JOIN veterinario v ON v.id=x.veterinario_id AND v.activo=TRUE JOIN mascota m ON m.id=x.mascota_id WHERE x.id=:id AND x.sucursal_id=:branch AND x.estado IN ('PENDING','CONFIRMED') AND x.inicio>:now AND m.archivado_en IS NULL";
   case VACCINE,DEWORMING->"SELECT CAST(x.proxima_fecha AS CHAR) stamp,(SELECT r.propietario_id FROM responsabilidad r WHERE r.vigente=m.id) owner_id,v.usuario_id user_id FROM aplicacion x JOIN consulta c ON c.id=x.consulta_id JOIN mascota m ON m.id=c.mascota_id JOIN veterinario v ON v.id=x.veterinario_id AND v.activo=TRUE WHERE x.id=:id AND x.sucursal_id=:branch AND x.proxima_fecha>=:today AND m.archivado_en IS NULL AND NOT EXISTS(SELECT 1 FROM aplicacion a WHERE a.seguimiento_de_id=x.id)";
   case FOLLOW_UP->"SELECT CAST(x.programado_en AS CHAR) stamp,(SELECT r.propietario_id FROM responsabilidad r WHERE r.vigente=m.id) owner_id,v.usuario_id user_id FROM notificacion_seguimiento x JOIN consulta c ON c.id=x.consulta_id JOIN mascota m ON m.id=c.mascota_id JOIN veterinario v ON v.id=c.veterinario_id AND v.activo=TRUE WHERE x.id=:id AND c.sucursal_id=:branch AND x.completado_en IS NULL AND m.archivado_en IS NULL AND x.programado_en>:now";
   case HOSPITALIZATION->"SELECT CAST(:today AS CHAR) stamp,NULL owner_id,v.usuario_id user_id FROM hospitalizacion x JOIN consulta c ON c.id=x.consulta_id JOIN veterinario v ON v.id=x.veterinario_id AND v.activo=TRUE WHERE x.id=:id AND c.sucursal_id=:branch AND x.alta_en IS NULL AND COALESCE((SELECT MAX(m.ocurrido_en) FROM hospitalizacion_monitorizacion m WHERE m.hospitalizacion_id=x.id),x.ingresado_en)<=:threshold";
   case LOW_STOCK->"SELECT CAST(:today AS CHAR) stamp,NULL owner_id,NULL user_id FROM producto p LEFT JOIN lote l ON l.producto_id=p.id AND l.tipo IN ('PROPIO','SIN_LOTE') LEFT JOIN existencia e ON e.lote_id=l.id AND e.sucursal_id=:branch WHERE p.id=:id AND p.archivado_en IS NULL GROUP BY p.id,p.minimo HAVING COALESCE(SUM(CASE WHEN l.caduca_en IS NULL OR l.caduca_en>=:today THEN e.cantidad ELSE 0 END),0)<p.minimo";
   case EXPIRY->"SELECT CAST(:today AS CHAR) stamp,NULL owner_id,NULL user_id FROM lote l JOIN existencia e ON e.lote_id=l.id WHERE l.id=:id AND e.sucursal_id=:branch AND e.cantidad>0 AND l.caduca_en<=:dayUntil AND EXISTS(SELECT 1 FROM producto p WHERE p.id=l.producto_id AND p.archivado_en IS NULL)";
  };
  int lead=rules(job.branch()).stream().filter(r->r.type()==job.type()&&r.channel()==job.channel()).map(Rule::leadMinutes).findFirst().orElse(1440);
  var rows=db.sql(sql).params(Map.of("id",job.source(),"branch",job.branch(),"now",utc(now),"today",now.atZone(zone).toLocalDate(),"threshold",utc(now.minusSeconds(lead*60L)),"dayUntil",now.plusSeconds(lead*60L).atZone(zone).toLocalDate())).query().listOfRows();
  if(rows.isEmpty())return false;var row=rows.getFirst();
  if(!Objects.equals(row.get("stamp").toString(),job.stamp()))return false;
  if(job.owner()!=null)return row.get("owner_id") instanceof Number n&&n.longValue()==job.owner();
  if(job.type()==Kind.LOW_STOCK||job.type()==Kind.EXPIRY)return true;
  return row.get("user_id") instanceof Number n&&n.longValue()==job.user();
 }
 Job job(long id){return db.sql("SELECT * FROM notificacion WHERE id=?").param(id).query((r,n)->new Job(r.getLong("id"),r.getLong("sucursal_id"),Kind.valueOf(r.getString("tipo")),Channel.valueOf(r.getString("canal")),r.getLong("origen_id"),r.getString("marca"),r.getString("destinatario"),r.getObject("usuario_id",Long.class),r.getObject("propietario_id",Long.class),r.getString("asunto"),r.getString("cuerpo"),r.getInt("intentos"),instant(r,"vence_en"),r.getString("bloqueo"))).single();}
}
