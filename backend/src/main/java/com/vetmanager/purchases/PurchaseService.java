package com.vetmanager.purchases;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import com.vetmanager.inventory.*;
import com.vetmanager.purchases.PurchaseDtos.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
@Service @Profile("mysql")
class PurchaseService{
 private final PurchaseRepository repo;private final InventoryStock stock;private final SupplierDirectory suppliers;private final ZoneId zone;
 PurchaseService(PurchaseRepository repo,InventoryStock stock,SupplierDirectory suppliers,@Value("${vet.agenda.zone}")String zone){
  this.repo=repo;this.stock=stock;this.suppliers=suppliers;this.zone=ZoneId.of(zone);
 }
 @Transactional(readOnly=true) List<Order> orders(String q,State state,Long supplier,int page){return repo.orders(q,state,supplier,page);}
 @Transactional(readOnly=true) Context context(String q){return new Context(suppliers.all(),repo.products(q),LocalDate.now(zone),zone.getId());}
 @Transactional(readOnly=true) Detail detail(long id){
  Order order=repo.order(id);var lines=repo.lines(id);var receipts=repo.receipts(id);var returns=repo.returns(id);
  return new Detail(order,lines,receipts,returns,repo.events(id),
   lines.stream().map(l->l.quantity().multiply(l.unitCost())).reduce(BigDecimal.ZERO,BigDecimal::add),
   receipts.stream().map(l->l.quantity().multiply(l.unitCost())).reduce(BigDecimal.ZERO,BigDecimal::add),
   returns.stream().map(l->l.quantity().multiply(l.unitCost())).reduce(BigDecimal.ZERO,BigDecimal::add));
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) Detail save(long actor,Long id,Draft input){
  stock.lockActor(actor);String type=id==null?"CREATE":"EDIT",hash=hash(type,id,input);
  Long replay=replay(input.operationId(),actor,type,hash,id);if(replay!=null)return detail(replay);
  if(id!=null){repo.lock(id);Order before=repo.order(id);version(before,input.expectedVersion());if(before.state()!=State.DRAFT)throw conflict("Solo se editan borradores.");}
  Supplier supplier=suppliers.get(input.supplierId());if(!supplier.active())throw new PurchaseError(422,"Selecciona un proveedor activo.");
  if(!com.vetmanager.common.validation.BusinessRules.distinct(input.lines().stream().map(LineInput::productId).toList()))throw new PurchaseError(422,"Agrupa cada producto en una única línea de orden.");
  stock.lockProducts(input.lines().stream().map(LineInput::productId).toList());
  var products=input.lines().stream().map(l->repo.product(l.productId())).toList();
  if(id==null)id=repo.create(actor,input,supplier.name());else{repo.update(id,actor,input,supplier.name());repo.clearDraft(id);}
  for(int i=0;i<input.lines().size();i++)repo.line(id,input.lines().get(i),products.get(i));
  operation(input.operationId(),id,actor,type,hash);repo.event(id,actor,type,input);return detail(id);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) Detail transition(long actor,long id,Change input,boolean submit){
  stock.lockActor(actor);String type=submit?"SUBMIT":"CANCEL",hash=hash(type,id,input);
  Long replay=replay(input.operationId(),actor,type,hash,id);if(replay!=null)return detail(id);
  repo.lock(id);Order order=repo.order(id);version(order,input.expectedVersion());
  var lines=repo.lines(id);
  if(submit){
   if(order.state()!=State.DRAFT)throw conflict("Solo se envían borradores.");
   if(!suppliers.get(Long.parseLong(order.supplierId())).active())throw conflict("El proveedor está inactivo.");
   stock.lockProducts(lines.stream().map(l->Long.parseLong(l.productId())).toList());
   for(Line line:lines)compatible(line);
  }else if(order.state()==State.CANCELLED||order.state()==State.RECEIVED)throw conflict("La orden ya está cerrada.");
  operation(input.operationId(),id,actor,type,hash);repo.touch(id,actor,submit?State.SUBMITTED:State.CANCELLED);
  repo.event(id,actor,type,input);return detail(id);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) Detail receive(long actor,long id,Receipt input){
  stock.lockActor(actor);String hash=hash("RECEIVE",id,input);
  Long replay=replay(input.operationId(),actor,"RECEIVE",hash,id);if(replay!=null)return detail(id);
  repo.lock(id);Order order=repo.order(id);version(order,input.expectedVersion());
  if(order.state()!=State.SUBMITTED&&order.state()!=State.PARTIALLY_RECEIVED)throw conflict("La orden no admite recepciones.");
  var lines=repo.lines(id);
  stock.lockProducts(lines.stream().map(l->Long.parseLong(l.productId())).toList());
  operation(input.operationId(),id,actor,"RECEIVE",hash);long receipt=repo.receipt(id,actor,input);
  var remaining=new HashMap<Long,BigDecimal>();
  for(Line line:lines)remaining.put(Long.parseLong(line.id()),line.quantity().subtract(line.received()));
  for(ReceiptLine item:input.lines()){
   Line line=lines.stream().filter(l->l.id().equals(Long.toString(item.orderLineId()))).findFirst().orElseThrow(()->new PurchaseError(422,"La línea no pertenece a esta orden."));
   compatible(line);
   BigDecimal pending=remaining.get(item.orderLineId());
   if(item.quantity().compareTo(pending)>0)throw conflict("La recepción supera la cantidad pendiente.");
   remaining.put(item.orderLineId(),pending.subtract(item.quantity()));
   InventoryMovement movement=stock.receivePurchase(actor,UUID.randomUUID(),Long.parseLong(line.productId()),Long.parseLong(order.supplierId()),
    item.batchCode(),item.expiresAt(),item.quantity(),"Recepción de compra #"+id+": "+shortReason(input.reason()));
   repo.received(receipt,id,item,movement.id());
  }
  boolean complete=remaining.values().stream().allMatch(q->q.signum()==0);
  repo.touch(id,actor,complete?State.RECEIVED:State.PARTIALLY_RECEIVED);repo.event(id,actor,"RECEIVE",input);return detail(id);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) Detail returnGoods(long actor,long id,ReturnInput input){
  stock.lockActor(actor);String hash=hash("RETURN",id,input);
  Long replay=replay(input.operationId(),actor,"RETURN",hash,id);if(replay!=null)return detail(id);
  repo.lock(id);Order order=repo.order(id);version(order,input.expectedVersion());
  var received=repo.receipts(id);
  if(received.isEmpty())throw conflict("La orden no tiene recepciones.");
  if(input.lines().stream().map(ReturnLine::receiptLineId).distinct().count()!=input.lines().size())throw new PurchaseError(422,"Agrupa cada recepción en una línea de devolución.");
  var originals=input.lines().stream().map(item->received.stream().filter(r->r.id().equals(Long.toString(item.receiptLineId()))).findFirst()
   .orElseThrow(()->new PurchaseError(422,"La recepción no pertenece a esta orden."))).toList();
  stock.lockProducts(originals.stream().map(r->Long.parseLong(r.productId())).toList());
  operation(input.operationId(),id,actor,"RETURN",hash);long header=repo.returnHeader(id,actor,input);
  for(int i=0;i<input.lines().size();i++){
   ReturnLine item=input.lines().get(i);Received original=originals.get(i);
   if(item.quantity().compareTo(original.quantity().subtract(original.returned()))>0)throw conflict("La devolución supera lo recibido pendiente de devolución.");
   InventoryMovement movement=stock.returnPurchase(actor,UUID.randomUUID(),Long.parseLong(original.productId()),Long.parseLong(original.batchId()),
    item.quantity(),"Devolución de compra #"+id+": "+shortReason(input.reason()));
   repo.returned(header,original,item.quantity(),movement.id());
  }
  repo.touch(id,actor,order.state());repo.event(id,actor,"RETURN",input);return detail(id);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) Supplier archive(long actor,long id,Archive input){
  stock.lockActor(actor);Supplier previous=suppliers.get(id);
  return suppliers.save(actor,id,new SupplierInput(previous.name(),previous.phone(),previous.email(),previous.address(),false,input.expectedVersion(),input.reason()));
 }
 private void compatible(Line line){
  ProductOption current=repo.product(Long.parseLong(line.productId()));
  if(!current.unit().equals(line.unit())||current.lotControlled()!=line.lotControlled())throw conflict("La unidad o el control de lote del producto cambió. Revisa la orden antes de recibir.");
 }
 private void version(Order order,long version){com.vetmanager.common.validation.BusinessRules.version(order.version(),version,()->conflict("La orden cambió. Recarga y revisa los datos."));}
 private Long replay(UUID operation,long actor,String type,String hash,Long order){
  var found=repo.operation(operation);if(found.isEmpty())return null;var previous=found.get();
  if(previous.actor()!=actor||!previous.type().equals(type)||!previous.hash().equals(hash)||(order!=null&&previous.order()!=order))
   throw conflict("La clave de operación ya se utilizó con otros datos.");
  return previous.order();
 }
 private void operation(UUID id,long order,long actor,String type,String hash){
  try{repo.operation(id,order,actor,type,hash);}catch(DataIntegrityViolationException ex){throw conflict("La clave de operación ya está en uso.");}
 }
 private String hash(String type,Long id,Object input){
  try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((type+":"+id+":"+repo.encode(input)).getBytes(StandardCharsets.UTF_8)));}
  catch(NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}
 }
 private static String shortReason(String value){return value.length()>170?value.substring(0,170):value;}
 private static PurchaseError conflict(String message){return new PurchaseError(409,message);}
}
