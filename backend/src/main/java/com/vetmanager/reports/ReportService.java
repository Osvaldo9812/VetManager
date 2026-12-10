package com.vetmanager.reports;
import java.math.BigDecimal;import java.time.*;import java.util.*;
import com.vetmanager.branches.*;import com.vetmanager.security.AuthService.Identity;
import org.springframework.beans.factory.annotation.Value;import org.springframework.context.annotation.Profile;import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.*;
@Service @Profile("mysql")
public class ReportService {
 public record Row(String day,String branch,String label,String status,String unit,String quantity,String amount,String currency){}
 public record Point(String day,String unit,String value){}
 public record Metric(String label,String value,String unit){}
 public record Result(String type,String title,String from,String to,String zone,List<BranchService.Branch> branches,String generatedAt,String definition,List<Metric> totals,List<Point> series,List<Row> rows,int total,int page,int size){}
 public record Kind(String type,String label){}
 public record Context(List<Kind> types,List<BranchService.Branch> branches,String from,String to,String zone){}
 private final JdbcClient db;private final BranchService branches;private final ZoneId zone;
 public ReportService(JdbcClient db,BranchService branches,@Value("${vet.agenda.zone:America/Mexico_City}")String zone){this.db=db;this.branches=branches;this.zone=ZoneId.of(zone);}
 public Context context(Identity actor){var today=LocalDate.now(zone);return new Context(Arrays.stream(ReportType.values()).filter(t->actor.permissions().contains(t.permission)).map(t->new Kind(t.name(),t.label)).toList(),branches.reportAllowed(actor),today.withDayOfMonth(1).toString(),today.toString(),zone.toString());}
 @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
 public Result read(Identity actor,ReportType type,LocalDate from,LocalDate to,long branch,int page,int size,int days,boolean export){
  if(!actor.permissions().contains(type.permission)||export&&!actor.permissions().contains("REPORT_EXPORT"))throw new BranchError(403,"No tienes permiso para este reporte.");
  if(from==null||to==null||to.isBefore(from)||java.time.temporal.ChronoUnit.DAYS.between(from,to)>365||to.isAfter(LocalDate.now(zone))||page<0||page>100000||size<1||size>100||days<0||days>365)throw new BranchError(422,"Revisa el periodo (máximo 366 días hasta hoy), página y horizonte de caducidad.");
  long selected=branch<0?BranchScope.id():branch;
  var allowed=branches.reportAllowed(actor);var scope=allowed.stream().filter(b->selected==0||Long.parseLong(b.id())==selected).toList();
  if(scope.isEmpty())throw new BranchError(403,"No tienes acceso a esa sucursal.");
  Map<String,Object> params=new HashMap<>();params.put("branches",scope.stream().map(b->Long.parseLong(b.id())).toList());
  params.put("start",utc(from));params.put("end",utc(to.plusDays(1)));params.put("from",from);params.put("to",to);params.put("expiry",to.plusDays(days));
  StringBuilder dates=new StringBuilder();int index=0;for(LocalDate day=from;!day.isAfter(to);day=day.plusDays(1)){
   if(index>0)dates.append(" UNION ALL ");dates.append("SELECT :d"+index+" AS fecha,:s"+index+" AS inicio,:e"+index+" AS fin");
   params.put("d"+index,day);params.put("s"+index,utc(day));params.put("e"+index,utc(day.plusDays(1)));index++;
  }
  String events=events(type);boolean money=actor.permissions().contains("REPORT_FINANCE");
  String sql="WITH dias AS ("+dates+"), eventos AS ("+events+") SELECT CAST(d.fecha AS CHAR) dia,s.nombre sucursal,e.label,e.status,e.unit,SUM(e.quantity) quantity,"+(money?"SUM(e.amount)":"NULL")+" amount,"+(money?"e.currency":"NULL")+" currency FROM eventos e JOIN dias d ON e.momento>=d.inicio AND e.momento<d.fin JOIN sucursal s ON s.id=e.branch GROUP BY d.fecha,s.id,s.nombre,e.label,e.status,e.unit"+(money?",e.currency":"")+" ORDER BY d.fecha,s.id,e.label,e.status,e.unit LIMIT 5001";
  // Snapshots use one cutoff row per lot, rather than assigning prior movements to daily activity.
  if(type==ReportType.INVENTORY||type==ReportType.EXPIRING)sql="SELECT CAST(:to AS CHAR) dia,s.nombre sucursal,CONCAT(p.sku,' · ',p.nombre,' · ',l.codigo,COALESCE(CONCAT(' · ',CAST(l.caduca_en AS CHAR)),'')) label,CASE WHEN l.caduca_en<:to THEN 'VENCIDO' ELSE 'DISPONIBLE' END status,p.unidad unit,SUM(m.delta) quantity,NULL amount,NULL currency FROM movimiento_stock m JOIN sucursal s ON s.id=m.sucursal_id JOIN lote l ON l.id=m.lote_id JOIN producto p ON p.id=l.producto_id WHERE m.sucursal_id IN (:branches) AND m.creado_en<:end AND l.tipo<>'EXTERNO' "+(type==ReportType.EXPIRING?" AND l.caduca_en BETWEEN :to AND :expiry ":"")+" GROUP BY s.id,s.nombre,p.id,p.sku,p.nombre,p.unidad,l.id,l.codigo,l.caduca_en HAVING SUM(m.delta)<>0 ORDER BY s.id,p.nombre,l.caduca_en,l.id LIMIT 5001";
  var all=db.sql(sql).params(params).query((r,n)->new Row(r.getString("dia"),r.getString("sucursal"),r.getString("label"),r.getString("status"),r.getString("unit"),r.getBigDecimal("quantity").toPlainString(),r.getBigDecimal("amount")==null?null:r.getBigDecimal("amount").toPlainString(),r.getString("currency"))).list();
  if(all.size()>5000)throw new BranchError(422,"El reporte excede 5000 grupos; reduce el periodo o selecciona una sucursal.");
  Map<String,BigDecimal> sums=new LinkedHashMap<>();for(var r:all){sums.merge(r.unit(),new BigDecimal(r.quantity()),BigDecimal::add);if(r.amount()!=null)sums.merge(r.currency(),new BigDecimal(r.amount()),BigDecimal::add);}
  var totals=sums.entrySet().stream().map(e->new Metric("Total neto",e.getValue().toPlainString(),e.getKey())).toList();
  Map<String,BigDecimal> points=new TreeMap<>();for(var r:all){points.merge(r.day()+"|"+r.unit(),new BigDecimal(r.quantity()),BigDecimal::add);if(r.amount()!=null)points.merge(r.day()+"|"+r.currency(),new BigDecimal(r.amount()),BigDecimal::add);}
  var series=points.entrySet().stream().map(e->new Point(e.getKey().split("\\|",2)[0],e.getKey().split("\\|",2)[1],e.getValue().toPlainString())).toList();
  var rows=export?all:all.stream().skip((long)page*size).limit(size).toList();
  return new Result(type.name(),type.label,from.toString(),to.toString(),zone.toString(),scope,Instant.now().toString(),definition(type),totals,series,rows,all.size(),page,size);
 }
 private LocalDateTime utc(LocalDate day){return LocalDateTime.ofInstant(day.atStartOfDay(zone).toInstant(),ZoneOffset.UTC);}
 private String activity(String table,String time,String label,String status,String unit,String extra){return "SELECT x."+time+" momento,x.sucursal_id branch,"+label+" label,"+status+" status,'"+unit+"' unit,1 quantity,NULL amount,NULL currency FROM "+table+" x "+extra+" WHERE x.sucursal_id IN (:branches) AND x."+time+">=:start AND x."+time+"<:end";}
 private String events(ReportType type){return switch(type){
  case PATIENTS->activity("mascota","creado_en","e.nombre","IF(x.archivado_en IS NULL,'ACTIVO','ARCHIVADO')","pacientes","JOIN especie e ON e.id=x.especie_id");
  case CONSULTATIONS->activity("consulta","creado_en","'Consulta'","IF(x.cerrado_en IS NULL,'BORRADOR','FINALIZADA')","consultas","");
  case APPOINTMENTS->activity("cita","inicio","'Cita'","x.estado","citas","");
  case VACCINES->activity("aplicacion","aplicado_en","p.nombre","'APLICADA'","aplicaciones","JOIN producto p ON p.id=x.producto_id")+" AND x.tipo='VACUNA'";
  case PERFORMANCE->activity("consulta","creado_en","u.nombre","IF(x.cerrado_en IS NULL,'BORRADOR','FINALIZADA')","consultas","JOIN veterinario v ON v.id=x.veterinario_id JOIN usuario u ON u.id=v.usuario_id")+" UNION ALL "+activity("cita","inicio","u.nombre","x.estado","citas","JOIN veterinario v ON v.id=x.veterinario_id JOIN usuario u ON u.id=v.usuario_id");
  case SALES->"SELECT v.confirmado_en momento,v.sucursal_id branch,'Ventas' label,'VENTA' status,'operaciones' unit,1 quantity,v.total amount,v.moneda currency FROM venta v WHERE v.sucursal_id IN (:branches) AND v.confirmado_en>=:start AND v.confirmado_en<:end AND v.estado IN ('PAID','REFUNDED') UNION ALL SELECT r.creado_en,v.sucursal_id,'Ventas','REEMBOLSO','operaciones',-1,-v.total,v.moneda FROM reembolso r JOIN venta v ON v.id=r.venta_id WHERE v.sucursal_id IN (:branches) AND r.creado_en>=:start AND r.creado_en<:end";
  case MEDICINES->"SELECT v.confirmado_en momento,v.sucursal_id branch,l.nombre label,'VENTA' status,l.unidad unit,l.cantidad quantity,l.total amount,v.moneda currency FROM venta_linea l JOIN venta v ON v.id=l.venta_id JOIN producto p ON p.id=l.producto_id WHERE l.tipo='PRODUCT' AND p.es_medicamento=TRUE AND v.estado IN ('PAID','REFUNDED') AND v.sucursal_id IN (:branches) AND v.confirmado_en>=:start AND v.confirmado_en<:end UNION ALL SELECT r.creado_en,v.sucursal_id,l.nombre,'REEMBOLSO',l.unidad,-l.cantidad,-l.total,v.moneda FROM reembolso r JOIN venta v ON v.id=r.venta_id JOIN venta_linea l ON l.venta_id=v.id JOIN producto p ON p.id=l.producto_id WHERE l.tipo='PRODUCT' AND p.es_medicamento=TRUE AND v.sucursal_id IN (:branches) AND r.creado_en>=:start AND r.creado_en<:end";
  case INCOME->"SELECT p.creado_en momento,t.sucursal_id branch,p.metodo_nombre label,'COBRO' status,'pagos' unit,1 quantity,p.importe amount,t.moneda currency FROM pago p JOIN turno_caja t ON t.id=p.turno_id WHERE t.sucursal_id IN (:branches) AND p.creado_en>=:start AND p.creado_en<:end UNION ALL SELECT r.creado_en,t.sucursal_id,p.metodo_nombre,'REEMBOLSO','pagos',-1,-rp.importe,t.moneda FROM reembolso_pago rp JOIN reembolso r ON r.id=rp.reembolso_id JOIN pago p ON p.id=rp.pago_id JOIN turno_caja t ON t.id=r.turno_id WHERE t.sucursal_id IN (:branches) AND r.creado_en>=:start AND r.creado_en<:end";
  case EXPENSES->"SELECT d.inicio momento,x.sucursal_id branch,x.categoria label,IF(x.original_id IS NULL,'GASTO','REVERSIÓN') status,'registros' unit,IF(x.original_id IS NULL,1,-1) quantity,x.importe amount,x.moneda currency FROM gasto_administrativo x JOIN dias d ON d.fecha=x.fecha WHERE x.sucursal_id IN (:branches) AND x.fecha BETWEEN :from AND :to";
  default->"SELECT NULL momento,NULL branch,NULL label,NULL status,NULL unit,0 quantity,NULL amount,NULL currency WHERE FALSE";
 };}
 public static String definition(ReportType t){return switch(t){
 case PATIENTS->"Altas por fecha de registro y sucursal de alta; estado actual. No incluye datos personales.";
 case CONSULTATIONS->"Consultas creadas en el periodo; estado actual. Una consulta puede finalizar después del periodo.";
 case APPOINTMENTS->"Citas por fecha programada y estado actual, incluyendo COMPLETED y CANCELLED. No es la fecha del cambio de estado.";
 case VACCINES->"Número de aplicaciones VACUNA por fecha efectiva; no suma dosis ni presupone esquemas.";
 case MEDICINES->"Productos clasificados actualmente como medicamento. Clasificación desconocida excluida: clasifica el catálogo antes de interpretar el resultado. Unidades netas y devoluciones por su fecha.";
 case INVENTORY,EXPIRING->"Existencias reconstruidas con movimientos hasta el final del día de corte (hasta). Desde no afecta el saldo. No se suman unidades incompatibles; caducidad incluye el día de corte. Sin valoración monetaria.";
 case SALES->"Ventas confirmadas menos devoluciones registradas en el periodo. No suma pagos divididos como ventas adicionales.";
 case INCOME->"Cobros menos reembolsos por fecha de pago, todos los métodos. Excluye fondos iniciales y movimientos manuales de caja. No equivale a facturación fiscal.";
 case EXPENSES->"Gastos administrativos registrados como pagados y sus reversiones. No infiere pagos de órdenes de compra ni descuenta caja automáticamente.";
 case PERFORMANCE->"Volumen operativo por profesional: consultas creadas y citas programadas por estado. No mide calidad clínica ni suma consultas con citas.";
 };}
}
