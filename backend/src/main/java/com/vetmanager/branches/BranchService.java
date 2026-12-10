package com.vetmanager.branches;
import java.util.*;import com.vetmanager.security.AuthService.Identity;import com.vetmanager.inventory.InventoryStock;
import com.fasterxml.jackson.databind.ObjectMapper;import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;import org.springframework.jdbc.core.simple.JdbcClient;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;
@Service @Profile("mysql")
public class BranchService{
 public record Branch(String id,String code,String name,boolean active,long version){}
 public record Input(@NotBlank @Pattern(regexp="[A-Z0-9][A-Z0-9_-]{0,39}")String code,@NotBlank @Size(max=120)String name,boolean active,@Min(0)long expectedVersion,@NotBlank @Size(max=255)String reason){}
 public record Grant(boolean allowed,@NotBlank @Size(max=255)String reason){}
 public record User(String id,String name,boolean allowed){}
 public record Context(List<Branch> branches,String currentId){}
 private final JdbcClient db;private final InventoryStock actors;private final ObjectMapper json;
 BranchService(JdbcClient db,InventoryStock actors,ObjectMapper json){this.db=db;this.actors=actors;this.json=json;}
 @Transactional(readOnly=true) public List<Branch> allowed(Identity actor){return authorized(actor,true);}
 @Transactional(readOnly=true) public List<Branch> reportAllowed(Identity actor){return authorized(actor,false);}
 private List<Branch> authorized(Identity actor,boolean activeOnly){
  return db.sql("""
   SELECT s.* FROM sucursal s WHERE (:activeOnly=FALSE OR s.activo=TRUE) AND (:all OR
    EXISTS(SELECT 1 FROM usuario_sucursal u WHERE u.usuario_id=:actor AND u.sucursal_id=s.id AND u.permitido=TRUE) OR
    (s.id=1 AND NOT EXISTS(SELECT 1 FROM usuario_sucursal u WHERE u.usuario_id=:actor))) ORDER BY s.id
   """).param("activeOnly",activeOnly).param("all",actor.permissions().contains("BRANCH_ALL")).param("actor",Long.valueOf(actor.id())).query((r,n)->new Branch(r.getString("id"),r.getString("codigo"),r.getString("nombre"),r.getBoolean("activo"),r.getLong("version"))).list();
 }
 @Transactional(readOnly=true) public List<Branch> all(){return db.sql("SELECT * FROM sucursal ORDER BY id").query((r,n)->new Branch(r.getString("id"),r.getString("codigo"),r.getString("nombre"),r.getBoolean("activo"),r.getLong("version"))).list();}
 @Transactional public Branch save(long actor,Long id,Input input){
  actors.lockActor(actor);
  if(id!=null)db.sql("SELECT id FROM sucursal WHERE id=? FOR UPDATE").param(id).query(Long.class).optional().orElseThrow(()->new BranchError(404,"Sucursal no encontrada."));
  if(id!=null&&!input.active()&&db.sql("SELECT COUNT(*) FROM turno_caja WHERE sucursal_id=? AND estado='OPEN'").param(id).query(Integer.class).single()>0)throw new BranchError(409,"Cierra los turnos de caja antes de desactivar la sucursal.");
  try{
   if(id==null){db.sql("INSERT INTO sucursal(codigo,nombre,activo,creado_por) VALUES (?,?,?,?)").params(input.code(),input.name().strip(),input.active(),actor).update();id=db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();}
   else{int rows=db.sql("UPDATE sucursal SET nombre=?,activo=?,version=version+1 WHERE id=? AND codigo=? AND version=?").params(input.name().strip(),input.active(),id,input.code(),input.expectedVersion()).update();if(rows!=1)throw new BranchError(409,"La sucursal cambió; conserva su código y recarga.");}
  }catch(org.springframework.dao.DataIntegrityViolationException e){throw new BranchError(409,"El código de sucursal ya existe.");}
  event(actor,id,input);long key=id;return all().stream().filter(b->b.id().equals(Long.toString(key))).findFirst().orElseThrow();
 }
 @Transactional public void grant(long actor,long branch,long user,Grant input){
  actors.lockActor(actor);
  if(all().stream().noneMatch(b->b.id().equals(Long.toString(branch))))throw new BranchError(404,"Sucursal no encontrada.");
  db.sql("SELECT id FROM usuario WHERE id=? AND desactivado_en IS NULL").param(user).query(Long.class).optional().orElseThrow(()->new BranchError(404,"Usuario activo no encontrado."));
  // Preserve the documented implicit original-branch access when adding a first explicit grant.
  db.sql("INSERT IGNORE INTO usuario_sucursal(usuario_id,sucursal_id,permitido) VALUES (?,1,TRUE)").param(user).update();
  db.sql("INSERT INTO usuario_sucursal(usuario_id,sucursal_id,permitido) VALUES (?,?,?) ON DUPLICATE KEY UPDATE permitido=VALUES(permitido)").params(user,branch,input.allowed()).update();event(actor,branch,Map.of("userId",user,"allowed",input.allowed(),"reason",input.reason()));
 }
 @Transactional(readOnly=true) public List<User> users(long branch){return db.sql("""
  SELECT u.id,u.nombre,COALESCE(a.permitido,?=1 AND NOT EXISTS(SELECT 1 FROM usuario_sucursal x WHERE x.usuario_id=u.id)) AS permitido
  FROM usuario u LEFT JOIN usuario_sucursal a ON a.usuario_id=u.id AND a.sucursal_id=? WHERE u.desactivado_en IS NULL ORDER BY u.nombre,u.id
  """).params(branch,branch).query((r,n)->new User(r.getString(1),r.getString(2),r.getBoolean(3))).list();}
 private void event(long actor,long id,Object input){try{db.sql("INSERT INTO sucursal_evento(sucursal_id,creado_por,datos) VALUES (?,?,?)").params(id,actor,json.writeValueAsString(input)).update();}catch(com.fasterxml.jackson.core.JsonProcessingException e){throw new IllegalStateException(e);}}
}
