package com.vetmanager.purchases;
import com.vetmanager.branches.BranchScope;
import java.math.BigDecimal;
import java.sql.*;
import java.time.*;
import java.util.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.vetmanager.purchases.PurchaseDtos.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
@Repository @Profile("mysql")
class PurchaseRepository{
 private final JdbcClient db;private final ObjectMapper json;
 PurchaseRepository(JdbcClient db,ObjectMapper json){this.db=db;this.json=json;}
 private static final String ORDERS="SELECT o.*,u.nombre AS actor FROM orden_compra o JOIN usuario u ON u.id=o.creado_por ";
 List<Order> orders(String q,State state,Long supplier,int page){
  String pattern="%"+q.strip().replace("!","!!").replace("%","!%").replace("_","!_")+"%";
  return db.sql(ORDERS+"""
   WHERE o.sucursal_id=:branch AND (o.proveedor_nombre LIKE :q ESCAPE '!' OR CAST(o.id AS CHAR) LIKE :q ESCAPE '!')
   AND (:state IS NULL OR o.estado=:state) AND (:supplier IS NULL OR o.proveedor_id=:supplier)
   ORDER BY o.id DESC LIMIT 21 OFFSET :offset
   """).param("branch",BranchScope.id()).param("q",pattern).param("state",state==null?null:state.name(),Types.VARCHAR)
   .param("supplier",supplier,Types.BIGINT).param("offset",page*20).query(this::orderRow).list();
 }
 Order order(long id){return db.sql(ORDERS+" WHERE o.id=? AND o.sucursal_id=?").params(id,BranchScope.id()).query(this::orderRow).optional().orElseThrow(()->new PurchaseError(404,"Orden no encontrada."));}
 void lock(long id){db.sql("SELECT id FROM orden_compra WHERE id=? AND sucursal_id=? FOR UPDATE").params(id,BranchScope.id()).query(Long.class).optional().orElseThrow(()->new PurchaseError(404,"Orden no encontrada."));}
 private Order orderRow(ResultSet r,int n)throws SQLException{
  return new Order(r.getString("id"),r.getString("proveedor_id"),r.getString("proveedor_nombre"),r.getString("moneda"),
   State.valueOf(r.getString("estado")),r.getString("notas"),r.getLong("version"),r.getString("actor"),instant(r,"creado_en"),instant(r,"actualizado_en"));
 }
 List<ProductOption> products(String q){
  return db.sql("""
   SELECT id,sku,nombre,unidad,control_lote FROM producto WHERE archivado_en IS NULL
   AND (nombre LIKE :q ESCAPE '!' OR sku LIKE :q ESCAPE '!') ORDER BY nombre,id LIMIT 50
   """).param("q","%"+q.strip().replace("!","!!").replace("%","!%").replace("_","!_")+"%")
   .query((r,n)->new ProductOption(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getBoolean(5))).list();
 }
 ProductOption product(long id){
  return db.sql("SELECT id,sku,nombre,unidad,control_lote FROM producto WHERE id=? AND archivado_en IS NULL")
   .param(id).query((r,n)->new ProductOption(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getBoolean(5)))
   .optional().orElseThrow(()->new PurchaseError(422,"El producto debe estar activo."));
 }
 long create(long actor,Draft input,String supplier){
  db.sql("INSERT INTO orden_compra(proveedor_id,proveedor_nombre,moneda,estado,notas,creado_por,actualizado_por,sucursal_id) VALUES (?,?,?,'DRAFT',?,?,?,?)")
   .params(input.supplierId(),supplier,input.currency(),input.notes().strip(),actor,actor,BranchScope.id()).update();return last();
 }
 void update(long id,long actor,Draft input,String supplier){
  db.sql("UPDATE orden_compra SET proveedor_id=?,proveedor_nombre=?,moneda=?,notas=? WHERE id=?")
   .params(input.supplierId(),supplier,input.currency(),input.notes().strip(),id).update();touch(id,actor,State.DRAFT);
 }
 void clearDraft(long id){db.sql("DELETE FROM orden_compra_linea WHERE orden_id=? AND recibida=0").param(id).update();}
 void line(long order,LineInput input,ProductOption product){
  db.sql("INSERT INTO orden_compra_linea(orden_id,producto_id,producto_nombre,sku,unidad,control_lote,cantidad,costo) VALUES (?,?,?,?,?,?,?,?)")
   .params(order,input.productId(),product.name(),product.sku(),product.unit(),product.lotControlled(),input.quantity(),input.unitCost()).update();
 }
 List<Line> lines(long order){
  return db.sql("SELECT * FROM orden_compra_linea WHERE orden_id=? ORDER BY id").param(order)
   .query((r,n)->new Line(r.getString("id"),r.getString("producto_id"),r.getString("producto_nombre"),r.getString("sku"),r.getString("unidad"),r.getBoolean("control_lote"),
    r.getBigDecimal("cantidad"),r.getBigDecimal("costo"),r.getBigDecimal("recibida"))).list();
 }
 void touch(long id,long actor,State state){
  db.sql("UPDATE orden_compra SET estado=?,actualizado_por=?,actualizado_en=UTC_TIMESTAMP(6),version=version+1 WHERE id=?")
   .params(state.name(),actor,id).update();
 }
 record Operation(long order,long actor,String type,String hash){}
 Optional<Operation> operation(UUID id){
  return db.sql("SELECT orden_id,creado_por,tipo,huella FROM compra_operacion WHERE id=?").param(id.toString())
   .query((r,n)->new Operation(r.getLong(1),r.getLong(2),r.getString(3),r.getString(4))).optional();
 }
 void operation(UUID id,long order,long actor,String type,String hash){
  db.sql("INSERT INTO compra_operacion(id,orden_id,tipo,huella,creado_por) VALUES (?,?,?,?,?)").params(id.toString(),order,type,hash,actor).update();
 }
 long receipt(long order,long actor,Receipt input){
  db.sql("INSERT INTO recepcion_compra(orden_id,operacion_id,motivo,creado_por) VALUES (?,?,?,?)").params(order,input.operationId().toString(),input.reason().strip(),actor).update();return last();
 }
 void received(long receipt,long order,ReceiptLine input,String movement){
  db.sql("INSERT INTO recepcion_compra_linea(recepcion_id,orden_id,orden_linea_id,movimiento_id,cantidad,costo) VALUES (?,?,?,?,?,?)")
   .params(receipt,order,input.orderLineId(),movement,input.quantity(),input.unitCost()).update();
  int changed=db.sql("UPDATE orden_compra_linea SET recibida=recibida+? WHERE id=? AND orden_id=? AND recibida+?<=cantidad")
   .params(input.quantity(),input.orderLineId(),order,input.quantity()).update();
  if(changed!=1)throw new PurchaseError(409,"La recepción supera lo pendiente.");
 }
 List<Received> receipts(long order){
  return db.sql("""
   SELECT d.*,r.motivo,r.creado_en,u.nombre AS actor,m.producto_id,m.producto_nombre,m.lote_id,l.codigo,l.caduca_en
   FROM recepcion_compra_linea d JOIN recepcion_compra r ON r.id=d.recepcion_id
   JOIN usuario u ON u.id=r.creado_por JOIN movimiento_stock m ON m.id=d.movimiento_id
   JOIN lote l ON l.id=m.lote_id WHERE d.orden_id=? ORDER BY d.id DESC
   """).param(order).query((r,n)->new Received(r.getString("id"),r.getString("recepcion_id"),r.getString("orden_linea_id"),r.getString("producto_id"),
    r.getString("producto_nombre"),r.getString("lote_id"),r.getString("codigo"),r.getObject("caduca_en",LocalDate.class),
    r.getBigDecimal("cantidad"),r.getBigDecimal("costo"),r.getBigDecimal("devuelta"),r.getString("movimiento_id"),r.getString("motivo"),r.getString("actor"),instant(r,"creado_en"))).list();
 }
 long returnHeader(long order,long actor,ReturnInput input){
  db.sql("INSERT INTO devolucion_compra(orden_id,operacion_id,motivo,creado_por) VALUES (?,?,?,?)").params(order,input.operationId().toString(),input.reason().strip(),actor).update();return last();
 }
 void returned(long header,Received original,BigDecimal quantity,String movement){
  db.sql("INSERT INTO devolucion_compra_linea(devolucion_id,recepcion_linea_id,movimiento_id,cantidad,costo) VALUES (?,?,?,?,?)")
   .params(header,original.id(),movement,quantity,original.unitCost()).update();
  int changed=db.sql("UPDATE recepcion_compra_linea SET devuelta=devuelta+? WHERE id=? AND devuelta+?<=cantidad").params(quantity,original.id(),quantity).update();
  if(changed!=1)throw new PurchaseError(409,"La devolución supera lo recibido disponible para devolver.");
 }
 List<Returned> returns(long order){
  return db.sql("""
   SELECT d.*,h.motivo,h.creado_en,u.nombre AS actor,m.producto_nombre,l.codigo
   FROM devolucion_compra_linea d JOIN devolucion_compra h ON h.id=d.devolucion_id
   JOIN movimiento_stock m ON m.id=d.movimiento_id JOIN lote l ON l.id=m.lote_id
   JOIN usuario u ON u.id=h.creado_por WHERE h.orden_id=? ORDER BY d.id DESC
   """).param(order).query((r,n)->new Returned(r.getString("id"),r.getString("recepcion_linea_id"),r.getString("producto_nombre"),r.getString("codigo"),
    r.getBigDecimal("cantidad"),r.getBigDecimal("costo"),r.getString("movimiento_id"),r.getString("motivo"),r.getString("actor"),instant(r,"creado_en"))).list();
 }
 void event(long order,long actor,String type,Object detail){
  db.sql("INSERT INTO compra_evento(orden_id,tipo,detalle,creado_por) VALUES (?,?,?,?)").params(order,type,encode(detail),actor).update();
 }
 List<Event> events(long order){
  return db.sql("SELECT e.*,u.nombre AS actor FROM compra_evento e JOIN usuario u ON u.id=e.creado_por WHERE orden_id=? ORDER BY e.id DESC")
   .param(order).query((r,n)->new Event(r.getString("id"),r.getString("tipo"),decode(r.getString("detalle")),r.getString("actor"),instant(r,"creado_en"))).list();
 }
 String encode(Object input){try{return json.writeValueAsString(input);}catch(JsonProcessingException ex){throw new IllegalStateException("No se pudo registrar la compra.",ex);}}
 private JsonNode decode(String value){try{return json.readTree(value);}catch(JsonProcessingException ex){throw new IllegalStateException("No se pudo leer la compra.",ex);}}
 private long last(){return db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();}
 private static Instant instant(ResultSet r,String key)throws SQLException{return r.getObject(key,LocalDateTime.class).toInstant(ZoneOffset.UTC);}
}
