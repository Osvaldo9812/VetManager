package com.vetmanager.cash;
import com.vetmanager.branches.BranchScope;
import java.math.BigDecimal;import java.sql.*;import java.time.*;import java.util.*;
import org.springframework.context.annotation.Profile;import org.springframework.jdbc.core.simple.JdbcClient;import org.springframework.stereotype.Repository;
import com.vetmanager.cash.CashDtos.*;import com.vetmanager.sales.PosError;
@Repository @Profile("mysql")
class CashRepository{
 private final JdbcClient db;CashRepository(JdbcClient db){this.db=db;}
 List<CashRegister> registers(){return db.sql("SELECT * FROM caja WHERE sucursal_id=? ORDER BY nombre,id").param(BranchScope.id()).query((r,n)->new CashRegister(r.getString("id"),r.getString("nombre"),r.getBoolean("activo"),r.getLong("version"))).list();}
 List<PaymentMethod> methods(){return db.sql("SELECT * FROM metodo_pago ORDER BY id").query((r,n)->new PaymentMethod(r.getString("id"),r.getString("codigo"),r.getString("nombre"),r.getBoolean("efectivo"),r.getBoolean("activo"),r.getLong("version"))).list();}
 long register(Long id,long actor,RegisterInput input){
  if(id==null){db.sql("INSERT INTO caja(nombre,activo,creado_por,sucursal_id) VALUES (?,?,?,?)").params(input.name().strip(),input.active(),actor,BranchScope.id()).update();return last();}
  int rows=db.sql("UPDATE caja SET nombre=?,activo=?,version=version+1 WHERE id=? AND version=?").params(input.name().strip(),input.active(),id,input.expectedVersion()).update();
  if(rows!=1)throw new PosError(409,"La caja cambió. Recarga su catálogo.");return id;
 }
 void lockRegister(long id){db.sql("SELECT id FROM caja WHERE id=? AND sucursal_id=? FOR UPDATE").params(id,BranchScope.id()).query(Long.class).optional().orElseThrow(()->new PosError(404,"Caja no encontrada."));}
 void method(long id,MethodInput input){int rows=db.sql("UPDATE metodo_pago SET nombre=?,activo=?,version=version+1 WHERE id=? AND version=?").params(input.name().strip(),input.active(),id,input.expectedVersion()).update();if(rows!=1)throw new PosError(409,"El método cambió.");}
 private static final String SESSIONS="SELECT t.*,c.nombre AS caja,u.nombre AS cajero FROM turno_caja t JOIN caja c ON c.id=t.caja_id JOIN usuario u ON u.id=t.usuario_id ";
 List<CashSession> sessions(long actor,boolean all,int page){return db.sql(SESSIONS+" WHERE t.sucursal_id=? AND (? OR t.usuario_id=?) ORDER BY t.id DESC LIMIT 21 OFFSET ?").params(BranchScope.id(),all,actor,page*20).query(this::sessionRow).list();}
 CashSession current(long actor){return db.sql(SESSIONS+" WHERE t.usuario_id=? AND t.estado='OPEN' AND t.sucursal_id=?").params(actor,BranchScope.id()).query(this::sessionRow).optional().orElse(null);}
 CashSession session(long id){return db.sql(SESSIONS+" WHERE t.id=? AND t.sucursal_id=?").params(id,BranchScope.id()).query(this::sessionRow).optional().orElseThrow(()->new PosError(404,"Turno no encontrado."));}
 void lock(long id){db.sql("SELECT id FROM turno_caja WHERE id=? AND sucursal_id=? FOR UPDATE").params(id,BranchScope.id()).query(Long.class).optional().orElseThrow(()->new PosError(404,"Turno no encontrado."));}
 long open(long actor,long register,String currency,BigDecimal opening){db.sql("INSERT INTO turno_caja(caja_id,usuario_id,moneda,estado,fondo,sucursal_id) VALUES (?,?,?,'OPEN',?,?)").params(register,actor,currency,opening,BranchScope.id()).update();return last();}
 void touch(long id){db.sql("UPDATE turno_caja SET version=version+1 WHERE id=?").param(id).update();}
 void close(long id,BigDecimal counted,BigDecimal expected,String reason){
  db.sql("UPDATE turno_caja SET estado='CLOSED',contado=?,esperado_cierre=?,diferencia=?,motivo_cierre=?,cerrado_en=UTC_TIMESTAMP(6),version=version+1 WHERE id=?")
   .params(counted,expected,counted.subtract(expected),reason,id).update();
 }
 BigDecimal expected(long session){return db.sql("SELECT COALESCE(SUM(m.importe),0) FROM movimiento_caja m JOIN metodo_pago p ON p.id=m.metodo_id WHERE m.turno_id=? AND p.efectivo=TRUE").param(session).query(BigDecimal.class).single();}
 void movement(long actor,long session,long method,String type,BigDecimal amount,String reason,Long payment,Long refundPayment){
  db.sql("INSERT INTO movimiento_caja(turno_id,metodo_id,tipo,importe,motivo,pago_id,reembolso_pago_id,creado_por) VALUES (?,?,?,?,?,?,?,?)").params(session,method,type,amount,reason,payment,refundPayment,actor).update();
 }
 long payment(long actor,long sale,long session,PaymentMethod method,PaymentInput input){
  BigDecimal tendered=method.cash()?input.tendered():null,change=method.cash()?input.tendered().subtract(input.amount()):null;
  db.sql("INSERT INTO pago(venta_id,turno_id,metodo_id,metodo_nombre,efectivo,importe,entregado,cambio,referencia,creado_por) VALUES (?,?,?,?,?,?,?,?,?,?)")
   .params(sale,session,method.id(),method.name(),method.cash(),input.amount(),tendered,change,input.reference(),actor).update();return last();
 }
 public List<Payment> payments(long sale){return db.sql("SELECT p.*,u.nombre AS actor FROM pago p JOIN usuario u ON u.id=p.creado_por WHERE venta_id=? ORDER BY p.id")
  .param(sale).query((r,n)->new Payment(r.getString("id"),r.getString("venta_id"),r.getString("turno_id"),r.getString("metodo_id"),r.getString("metodo_nombre"),r.getBoolean("efectivo"),
   r.getBigDecimal("importe"),r.getBigDecimal("entregado"),r.getBigDecimal("cambio"),r.getString("referencia"),r.getString("actor"),instant(r,"creado_en"))).list();}
 long refundPayment(long refund,Payment original){db.sql("INSERT INTO reembolso_pago(reembolso_id,pago_id,importe) VALUES (?,?,?)").params(refund,original.id(),original.amount()).update();return last();}
 List<MethodTotal> totals(long session){return db.sql("""
  SELECT p.nombre,p.efectivo,
  COALESCE(SUM(CASE WHEN m.tipo='SALE' THEN m.importe ELSE 0 END),0) AS ventas,
  COALESCE(SUM(CASE WHEN m.tipo='REFUND' THEN -m.importe ELSE 0 END),0) AS reembolsos
  FROM movimiento_caja m JOIN metodo_pago p ON p.id=m.metodo_id WHERE m.turno_id=? GROUP BY p.id,p.nombre,p.efectivo ORDER BY p.id
  """).param(session).query((r,n)->new MethodTotal(r.getString(1),r.getBoolean(2),r.getBigDecimal(3),r.getBigDecimal(4),r.getBigDecimal(3).subtract(r.getBigDecimal(4)))).list();}
 List<CashMovement> movements(long session){return db.sql("""
  SELECT m.*,p.nombre AS metodo,p.efectivo,u.nombre AS actor FROM movimiento_caja m JOIN metodo_pago p ON p.id=m.metodo_id
  JOIN usuario u ON u.id=m.creado_por WHERE m.turno_id=? ORDER BY m.id
  """).param(session).query((r,n)->new CashMovement(r.getString("id"),r.getString("tipo"),r.getString("metodo"),r.getBoolean("efectivo"),r.getBigDecimal("importe"),
   r.getString("motivo"),r.getString("pago_id"),r.getString("reembolso_pago_id"),r.getString("actor"),instant(r,"creado_en"))).list();}
 private CashSession sessionRow(ResultSet r,int n)throws SQLException{return new CashSession(r.getString("id"),r.getString("caja_id"),r.getString("caja"),r.getString("usuario_id"),r.getString("cajero"),
  r.getString("moneda"),r.getString("estado"),r.getBigDecimal("fondo"),r.getBigDecimal("contado"),r.getBigDecimal("esperado_cierre"),r.getBigDecimal("diferencia"),
  r.getString("motivo_cierre"),r.getLong("version"),instant(r,"abierto_en"),instant(r,"cerrado_en"));}
 private static Instant instant(ResultSet r,String column)throws SQLException{LocalDateTime value=r.getObject(column,LocalDateTime.class);return value==null?null:value.toInstant(ZoneOffset.UTC);}
 private long last(){return db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();}
}
