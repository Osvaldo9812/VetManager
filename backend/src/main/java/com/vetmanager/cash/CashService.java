package com.vetmanager.cash;
import java.math.BigDecimal;import java.util.*;
import com.vetmanager.cash.CashDtos.*;import com.vetmanager.inventory.InventoryStock;import com.vetmanager.sales.*;
import org.springframework.beans.factory.annotation.Value;import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.*;
@Service @Profile("mysql")
public class CashService{
 private final com.vetmanager.branches.BranchGuard branches;
 private final CashRepository repo;private final InventoryStock stock;private final PosOperations ops;private final String currency;
 CashService(CashRepository repo,InventoryStock stock,PosOperations ops,com.vetmanager.branches.BranchGuard branches,@Value("${vet.sales.currency:MXN}")String currency){
  if(!currency.matches("[A-Z]{3}"))throw new IllegalArgumentException("Configura vet.sales.currency con tres letras mayúsculas.");
  this.branches=branches;this.repo=repo;this.stock=stock;this.ops=ops;this.currency=currency;
 }
 public String currency(){return currency;}
 @Transactional(readOnly=true) public Context context(long actor){return new Context(repo.registers(),repo.methods(),repo.current(actor),currency);}
 @Transactional(readOnly=true) public List<CashSession> sessions(long actor,boolean all,int page){return repo.sessions(actor,all,page);}
 @Transactional(readOnly=true) public Cut cut(long actor,long id,boolean all){
  CashSession session=repo.session(id);if(!all&&!session.cashierId().equals(Long.toString(actor)))throw new PosError(404,"Turno no disponible.");
  return new Cut(session,repo.expected(id),repo.totals(id),repo.movements(id));
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) public Cut open(long actor,Open input){
  stock.lockActor(actor);String hash=ops.hash(input);Long previous=ops.replay(input.operationId(),actor,"CASH_OPEN",hash);if(previous!=null)return cut(actor,previous,false);
  branches.lockActive();repo.lockRegister(input.registerId());CashRegister register=repo.registers().stream().filter(r->r.id().equals(Long.toString(input.registerId()))).findFirst().orElseThrow();
  if(!register.active())throw new PosError(409,"La caja está inactiva.");
  long id;try{id=repo.open(actor,input.registerId(),currency,Money.amount(input.opening()));}catch(DataIntegrityViolationException ex){throw new PosError(409,"El cajero o la caja ya tiene un turno abierto.");}
  repo.movement(actor,id,cashMethod(),"OPEN",input.opening(),"Fondo inicial",null,null);ops.record(input.operationId(),actor,"CASH_OPEN",id,hash);
  ops.event(actor,"SESSION",id,"OPEN",input);return cut(actor,id,false);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) public Cut close(long actor,long id,Close input){
  stock.lockActor(actor);String hash=ops.hash(List.of(id,input));Long previous=ops.replay(input.operationId(),actor,"CASH_CLOSE",hash);if(previous!=null)return cut(actor,previous,false);
  CashSession session=lockOpen(actor,id);version(session,input.expectedVersion());BigDecimal counted=Money.amount(input.counted()),expected=Money.amount(repo.expected(id));
  if(counted.compareTo(expected)!=0&&(input.reason()==null||input.reason().isBlank()))throw new PosError(422,"Justifica la diferencia entre efectivo contado y esperado.");
  repo.close(id,counted,expected,input.reason());ops.record(input.operationId(),actor,"CASH_CLOSE",id,hash);ops.event(actor,"SESSION",id,"CLOSE",input);return cut(actor,id,false);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) public Cut manual(long actor,long id,Manual input){
  stock.lockActor(actor);String hash=ops.hash(List.of(id,input));Long previous=ops.replay(input.operationId(),actor,"CASH_MOVE",hash);if(previous!=null)return cut(actor,previous,false);
  CashSession session=lockOpen(actor,id);version(session,input.expectedVersion());BigDecimal amount=Money.amount(input.amount());
  if(amount.signum()==0)throw new PosError(422,"El movimiento debe ser positivo.");
  BigDecimal delta=input.direction()==Direction.DEPOSIT?amount:amount.negate();checkExpected(id,delta);
  repo.movement(actor,id,cashMethod(),input.direction().name(),delta,input.reason(),null,null);repo.touch(id);
  ops.record(input.operationId(),actor,"CASH_MOVE",id,hash);ops.event(actor,"SESSION",id,"MANUAL",input);return cut(actor,id,false);
 }
 /** Must be called in the sale transaction, after actor and sale locks, before product locks. */
 public CashSession lockOpen(long actor,long id){
  repo.lock(id);CashSession session=repo.session(id);
  if(!session.cashierId().equals(Long.toString(actor)))throw new PosError(403,"Solo puedes operar tu propio turno.");
  if(!session.state().equals("OPEN"))throw new PosError(409,"El turno está cerrado.");
  if(!session.currency().equals(currency))throw new PosError(409,"La moneda del turno no coincide con la configuración.");return session;
 }
 public void capture(long actor,long sale,long session,BigDecimal total,List<PaymentInput> payments){
  if(!com.vetmanager.common.validation.BusinessRules.distinct(payments.stream().map(PaymentInput::methodId).toList()))throw new PosError(422,"Agrupa un pago por cada método.");
  BigDecimal sum=payments.stream().map(p->Money.amount(p.amount())).reduce(BigDecimal.ZERO,BigDecimal::add);
  if(sum.compareTo(total)!=0)throw new PosError(422,"Los pagos divididos deben sumar exactamente el total de la venta.");
  var methods=repo.methods();
  for(PaymentInput input:payments){
   PaymentMethod method=methods.stream().filter(m->m.id().equals(Long.toString(input.methodId()))&&m.active()).findFirst().orElseThrow(()->new PosError(422,"El método de pago no está activo."));
   if(method.cash()){
    if(input.tendered()==null||Money.amount(input.tendered()).compareTo(input.amount())<0)throw new PosError(422,"El efectivo entregado debe cubrir el importe.");
    checkExpected(session,input.amount());
   }else if(input.tendered()!=null||input.reference()==null||input.reference().isBlank())throw new PosError(422,"Registra una referencia de pago no efectivo, sin efectivo entregado.");
   long payment=repo.payment(actor,sale,session,method,input);
   repo.movement(actor,session,Long.parseLong(method.id()),"SALE",input.amount(),"Cobro de venta #"+sale,payment,null);
  }
  repo.touch(session);
 }
 public void refund(long actor,long sale,long session,long refund){
  for(Payment original:repo.payments(sale)){
   if(original.cash())checkExpected(session,original.amount().negate());
   long id=repo.refundPayment(refund,original);
   repo.movement(actor,session,Long.parseLong(original.methodId()),"REFUND",original.amount().negate(),"Reembolso de venta #"+sale,null,id);
  }
  repo.touch(session);
 }
 @Transactional(readOnly=true) public List<Payment> payments(long sale){return repo.payments(sale);}
 @Transactional(isolation=Isolation.READ_COMMITTED) public CashRegister register(long actor,Long id,RegisterInput input){
  stock.lockActor(actor);if(id!=null)repo.lockRegister(id);
  try{long key=repo.register(id,actor,input);ops.event(actor,"REGISTER",key,"CONFIGURE",input);return repo.registers().stream().filter(r->r.id().equals(Long.toString(key))).findFirst().orElseThrow();}
  catch(DataIntegrityViolationException ex){throw new PosError(409,"El nombre de caja ya existe.");}
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) public PaymentMethod method(long actor,long id,MethodInput input){
  stock.lockActor(actor);repo.method(id,input);ops.event(actor,"METHOD",id,"CONFIGURE",input);
  return repo.methods().stream().filter(m->m.id().equals(Long.toString(id))).findFirst().orElseThrow();
 }
 private long cashMethod(){return Long.parseLong(repo.methods().stream().filter(PaymentMethod::cash).findFirst().orElseThrow().id());}
 private void checkExpected(long id,BigDecimal delta){BigDecimal expected=repo.expected(id).add(delta);if(expected.signum()<0)throw new PosError(409,"El turno no tiene efectivo esperado suficiente.");Money.amount(expected);}
 private static void version(CashSession session,long version){com.vetmanager.common.validation.BusinessRules.version(session.version(),version,()->new PosError(409,"El turno cambió. Recarga el corte antes de continuar."));}
}
