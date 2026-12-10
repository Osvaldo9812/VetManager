package com.vetmanager.sales;
import com.vetmanager.branches.BranchScope;
import java.math.BigDecimal;import java.sql.*;import java.time.*;import java.util.*;
import com.fasterxml.jackson.databind.*;import com.vetmanager.sales.SaleDtos.*;
import org.springframework.context.annotation.Profile;import org.springframework.jdbc.core.simple.JdbcClient;import org.springframework.stereotype.Repository;
@Repository @Profile("mysql")
class SaleRepository{
 private final JdbcClient db;private final ObjectMapper json;SaleRepository(JdbcClient db,ObjectMapper json){this.db=db;this.json=json;}
 private String pattern(String q){return "%"+q.strip().replace("!","!!").replace("%","!%").replace("_","!_")+"%";}
 List<ProductOption> products(String q){return db.sql("""
  SELECT p.id,p.sku,p.nombre,p.unidad,p.requiere_receta,v.precio,v.version FROM producto p LEFT JOIN venta_precio v ON v.producto_id=p.id
  WHERE p.archivado_en IS NULL AND (p.nombre LIKE :q ESCAPE '!' OR p.sku LIKE :q ESCAPE '!') ORDER BY p.nombre,p.id LIMIT 50
  """).param("q",pattern(q)).query(this::productRow).list();}
 ProductOption product(long id){return db.sql("SELECT p.id,p.sku,p.nombre,p.unidad,p.requiere_receta,v.precio,v.version FROM producto p LEFT JOIN venta_precio v ON v.producto_id=p.id WHERE p.id=? AND p.archivado_en IS NULL")
  .param(id).query(this::productRow).optional().orElseThrow(()->new PosError(422,"El producto debe estar activo."));}
 private ProductOption productRow(ResultSet r,int n)throws SQLException{return new ProductOption(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getBoolean(5),r.getBigDecimal(6),r.getLong(7));}
 List<ServiceOption> services(String q,boolean all){return db.sql("SELECT * FROM servicio_venta WHERE (? OR activo=TRUE) AND (nombre LIKE ? ESCAPE '!' OR codigo LIKE ? ESCAPE '!') ORDER BY nombre,id LIMIT 50")
  .params(all,pattern(q),pattern(q)).query(this::serviceRow).list();}
 ServiceOption service(long id){return db.sql("SELECT * FROM servicio_venta WHERE id=?").param(id).query(this::serviceRow).optional().orElseThrow(()->new PosError(422,"Servicio no encontrado."));}
 void lockService(long id){db.sql("SELECT id FROM servicio_venta WHERE id=? FOR UPDATE").param(id).query(Long.class).optional().orElseThrow(()->new PosError(422,"Servicio no encontrado."));}
 private ServiceOption serviceRow(ResultSet r,int n)throws SQLException{return new ServiceOption(r.getString("id"),r.getString("codigo"),r.getString("nombre"),r.getBigDecimal("precio"),r.getBoolean("activo"),r.getLong("version"));}
 List<Customer> customers(String q){return db.sql("SELECT id,CONCAT(nombre,' ',apellidos) FROM propietario WHERE archivado_en IS NULL AND CONCAT(nombre,' ',apellidos) LIKE ? ESCAPE '!' ORDER BY nombre,apellidos,id LIMIT 50")
  .param(pattern(q)).query((r,n)->new Customer(r.getString(1),r.getString(2))).list();}
 String customer(Long id){if(id==null)return "Cliente de mostrador";return db.sql("SELECT CONCAT(nombre,' ',apellidos) FROM propietario WHERE id=? AND archivado_en IS NULL").param(id).query(String.class).optional().orElseThrow(()->new PosError(422,"El propietario debe estar activo."));}
 List<Patient> patients(long owner){return db.sql("SELECT m.id,m.nombre FROM mascota m JOIN responsabilidad r ON r.mascota_id=m.id AND r.hasta IS NULL WHERE r.propietario_id=? AND m.archivado_en IS NULL ORDER BY m.nombre,m.id")
  .param(owner).query((r,n)->new Patient(r.getString(1),r.getString(2))).list();}
 String patient(Long owner,Long pet){if(pet==null)return null;if(owner==null)throw new PosError(422,"Selecciona propietario para el paciente.");return patients(owner).stream().filter(p->p.id().equals(pet.toString())).map(Patient::name).findFirst().orElseThrow(()->new PosError(422,"La mascota debe pertenecer al propietario responsable activo."));}
 private static final String SALES="SELECT v.*,u.nombre AS actor FROM venta v JOIN usuario u ON u.id=v.creado_por ";
 List<Sale> sales(String q,String state,int page){return db.sql(SALES+" WHERE v.sucursal_id=? AND (?='' OR estado=?) AND (cliente LIKE ? ESCAPE '!' OR CAST(v.id AS CHAR) LIKE ? ESCAPE '!') ORDER BY v.id DESC LIMIT 21 OFFSET ?")
  .params(BranchScope.id(),state,state,pattern(q),pattern(q),page*20).query(this::saleRow).list();}
 Sale sale(long id){return db.sql(SALES+" WHERE v.id=? AND v.sucursal_id=?").params(id,BranchScope.id()).query(this::saleRow).optional().orElseThrow(()->new PosError(404,"Venta no encontrada."));}
 private Sale saleRow(ResultSet r,int n)throws SQLException{return new Sale(r.getString("id"),r.getString("estado"),r.getString("propietario_id"),r.getString("mascota_id"),r.getString("cliente"),r.getString("paciente"),r.getString("moneda"),r.getBigDecimal("total"),r.getLong("version"),r.getString("actor"),instant(r,"creado_en"),instant(r,"confirmado_en"));}
 void lock(long id){db.sql("SELECT id FROM venta WHERE id=? AND sucursal_id=? FOR UPDATE").params(id,BranchScope.id()).query(Long.class).optional().orElseThrow(()->new PosError(404,"Venta no encontrada."));}
 long create(long actor,String currency,Draft input,String customer,String patient,BigDecimal total){
  db.sql("INSERT INTO venta(estado,propietario_id,mascota_id,cliente,paciente,moneda,total,creado_por,sucursal_id) VALUES ('PENDING',?,?,?,?,?,?,?,?)")
   .params(input.ownerId(),input.petId(),customer,patient,currency,total,actor,BranchScope.id()).update();return last();
 }
 void update(long id,Draft input,String customer,String patient,BigDecimal total){db.sql("UPDATE venta SET propietario_id=?,mascota_id=?,cliente=?,paciente=?,total=?,version=version+1 WHERE id=?")
  .params(input.ownerId(),input.petId(),customer,patient,total,id).update();db.sql("DELETE FROM venta_linea WHERE venta_id=?").param(id).update();}
 void item(long id,SaleItem l){db.sql("INSERT INTO venta_linea(venta_id,tipo,producto_id,servicio_id,nombre,unidad,cantidad,precio,bruto,descuento,total,motivo_descuento,receta_referencia,receta_verificada) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)")
  .params(id,l.kind(),l.productId(),l.serviceId(),l.name(),l.unit(),l.quantity(),l.price(),l.gross(),l.discount(),l.total(),l.discountReason(),l.prescriptionReference(),l.prescriptionChecked()).update();}
 List<SaleItem> items(long id){return db.sql("SELECT * FROM venta_linea WHERE venta_id=? ORDER BY id").param(id).query((r,n)->new SaleItem(r.getString("id"),r.getString("tipo"),r.getString("producto_id"),r.getString("servicio_id"),r.getString("nombre"),r.getString("unidad"),r.getBigDecimal("cantidad"),r.getBigDecimal("precio"),r.getBigDecimal("bruto"),r.getBigDecimal("descuento"),r.getBigDecimal("total"),r.getString("motivo_descuento"),r.getString("receta_referencia"),r.getBoolean("receta_verificada"))).list();}
 void state(long id,String state){db.sql("UPDATE venta SET estado=?,version=version+1,confirmado_en=CASE WHEN ?='PAID' THEN UTC_TIMESTAMP(6) ELSE confirmado_en END WHERE id=?").params(state,state,id).update();}
 void allocation(long line,String movement){db.sql("INSERT INTO venta_salida(linea_id,movimiento_id) VALUES (?,?)").params(line,movement).update();}
 List<Allocation> allocations(long id){return db.sql("""
  SELECT s.id,s.linea_id,m.producto_id,m.lote_id,m.producto_nombre,l.codigo,l.caduca_en,-m.delta AS cantidad,m.id AS movimiento
  FROM venta_salida s JOIN venta_linea v ON v.id=s.linea_id JOIN movimiento_stock m ON m.id=s.movimiento_id JOIN lote l ON l.id=m.lote_id
  WHERE v.venta_id=? ORDER BY s.id
  """).param(id).query((r,n)->new Allocation(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6),r.getObject(7,LocalDate.class),r.getBigDecimal(8),r.getString(9))).list();}
 long refund(long actor,long sale,long session,String reason){db.sql("INSERT INTO reembolso(venta_id,turno_id,motivo,creado_por) VALUES (?,?,?,?)").params(sale,session,reason,actor).update();return last();}
 Refund refund(long sale){return db.sql("SELECT r.*,u.nombre AS actor FROM reembolso r JOIN usuario u ON u.id=r.creado_por WHERE venta_id=?").param(sale).query((r,n)->new Refund(r.getString("id"),r.getString("turno_id"),r.getString("motivo"),r.getString("actor"),instant(r,"creado_en"))).optional().orElse(null);}
 void returned(long refund,PhysicalReturn input,String movement){db.sql("INSERT INTO devolucion_venta(reembolso_id,salida_id,recibida,reintegrada,movimiento_id) VALUES (?,?,?,?,?)")
  .params(refund,input.allocationId(),input.received(),input.restock(),movement).update();}
 List<Returned> returns(long sale){return db.sql("SELECT d.* FROM devolucion_venta d JOIN reembolso r ON r.id=d.reembolso_id WHERE r.venta_id=? ORDER BY d.id").param(sale)
  .query((r,n)->new Returned(r.getString("salida_id"),r.getBigDecimal("recibida"),r.getBigDecimal("reintegrada"),r.getString("movimiento_id"))).list();}
 List<Event> events(long id){return db.sql("SELECT e.*,u.nombre AS actor FROM pos_evento e JOIN usuario u ON u.id=e.creado_por WHERE recurso='SALE' AND recurso_id=? ORDER BY e.id").param(id)
  .query((r,n)->new Event(r.getString("id"),r.getString("tipo"),decode(r.getString("detalle")),r.getString("actor"),instant(r,"creado_en"))).list();}
 private JsonNode decode(String value){try{return json.readTree(value);}catch(com.fasterxml.jackson.core.JsonProcessingException e){throw new IllegalStateException(e);}}
 void price(long product,PriceInput input){
  var version=db.sql("SELECT version FROM venta_precio WHERE producto_id=?").param(product).query(Long.class).optional();
  if(version.isEmpty()){if(input.expectedVersion()!=0)throw new PosError(409,"El precio cambió.");db.sql("INSERT INTO venta_precio(producto_id,precio) VALUES (?,?)").params(product,input.price()).update();}
  else{int rows=db.sql("UPDATE venta_precio SET precio=?,version=version+1 WHERE producto_id=? AND version=?").params(input.price(),product,input.expectedVersion()).update();if(rows!=1)throw new PosError(409,"El precio cambió.");}
 }
 long service(Long id,ServiceInput input){
  if(id==null){db.sql("INSERT INTO servicio_venta(codigo,nombre,precio,activo) VALUES (?,?,?,?)").params(input.code(),input.name().strip(),input.price(),input.active()).update();return last();}
  if(!service(id).code().equals(input.code()))throw new PosError(422,"El código del servicio se conserva.");
  int rows=db.sql("UPDATE servicio_venta SET nombre=?,precio=?,activo=?,version=version+1 WHERE id=? AND version=?").params(input.name().strip(),input.price(),input.active(),id,input.expectedVersion()).update();
  if(rows!=1)throw new PosError(409,"El servicio cambió.");return id;
 }
 private static Instant instant(ResultSet r,String key)throws SQLException{LocalDateTime t=r.getObject(key,LocalDateTime.class);return t==null?null:t.toInstant(ZoneOffset.UTC);}
 private long last(){return db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();}
}
