package com.vetmanager.sales;
import java.math.BigDecimal;import java.util.*;
import com.vetmanager.sales.SaleDtos.*;import com.vetmanager.cash.*;import com.vetmanager.inventory.*;
import org.springframework.context.annotation.Profile;import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.*;
@Service @Profile("mysql")
class SaleService{
 private final SaleRepository repo;private final CashService cash;private final InventoryStock stock;private final PosOperations ops;
 SaleService(SaleRepository repo,CashService cash,InventoryStock stock,PosOperations ops){this.repo=repo;this.cash=cash;this.stock=stock;this.ops=ops;}
 @Transactional(readOnly=true) Context context(long actor,String q,boolean config){var c=cash.context(actor);return new Context(repo.products(q),repo.services(q,config),c.methods(),c.current(),cash.currency());}
 @Transactional(readOnly=true) List<Customer> customers(String q){return repo.customers(q);}
 @Transactional(readOnly=true) List<Patient> patients(long owner){return repo.patients(owner);}
 @Transactional(readOnly=true) List<Sale> history(String q,String state,int page){return repo.sales(q,state,page);}
 @Transactional(readOnly=true) Detail detail(long id){return new Detail(repo.sale(id),repo.items(id),cash.payments(id),repo.allocations(id),repo.refund(id),repo.returns(id),repo.events(id));}
 @Transactional(isolation=Isolation.READ_COMMITTED) Detail save(long actor,Long id,Draft input,boolean discountAllowed){
  stock.lockActor(actor);String type=id==null?"SALE_CREATE":"SALE_EDIT",hash=ops.hash(Arrays.asList(id,input));
  Long previous=ops.replay(input.operationId(),actor,type,hash);if(previous!=null)return detail(previous);
  if(id!=null){repo.lock(id);Sale sale=repo.sale(id);version(sale,input.expectedVersion());pending(sale);}
  String customer=repo.customer(input.ownerId()),patient=repo.patient(input.ownerId(),input.petId());
  if(input.items().stream().map(i->i.kind()+":"+i.catalogId()).distinct().count()!=input.items().size())throw new PosError(422,"Agrupa cada producto o servicio en una línea.");
  lockCatalog(input.items());
  var lines=new ArrayList<SaleItem>();BigDecimal total=BigDecimal.ZERO;
  for(Item item:input.items()){
   String name,unit,product=null,service=null;BigDecimal price;
   if(item.kind()==Kind.PRODUCT){var p=repo.product(item.catalogId());if(p.price()==null)throw new PosError(422,"Configura el precio de venta del producto.");name=p.name();unit=p.unit();price=p.price();product=p.id();}
   else{var s=repo.service(item.catalogId());if(!s.active())throw new PosError(422,"El servicio está inactivo.");name=s.name();unit="servicio";price=s.price();service=s.id();}
   BigDecimal gross=Money.line(item.quantity(),price),discount=Money.amount(item.discount());
   if(discount.compareTo(gross)>0)throw new PosError(422,"El descuento no puede superar el importe de la línea.");
   if(discount.signum()>0&&(!discountAllowed||item.discountReason()==null||item.discountReason().isBlank()))
    throw new PosError(discountAllowed?422:403,"El descuento requiere permiso y motivo.");
   BigDecimal net=gross.subtract(discount);total=Money.amount(total.add(net));
   lines.add(new SaleItem(null,item.kind().name(),product,service,name,unit,item.quantity(),price,gross,discount,net,item.discountReason(),item.prescriptionReference(),item.prescriptionChecked()));
  }
  if(id==null)id=repo.create(actor,cash.currency(),input,customer,patient,total);else repo.update(id,input,customer,patient,total);
  for(SaleItem line:lines)repo.item(id,line);
  ops.record(input.operationId(),actor,type,id,hash);ops.event(actor,"SALE",id,type,Map.of("reason",input.reason(),"snapshot",Map.of("sale",repo.sale(id),"items",repo.items(id))));return detail(id);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) Detail checkout(long actor,long id,Checkout input,boolean dispenseAllowed){
  stock.lockActor(actor);String hash=ops.hash(List.of(id,input));Long previous=ops.replay(input.operationId(),actor,"SALE_PAY",hash);if(previous!=null)return detail(previous);
  repo.lock(id);Sale sale=repo.sale(id);version(sale,input.expectedVersion());pending(sale);
  if(!sale.currency().equals(cash.currency()))throw new PosError(409,"La moneda de la venta cambió de configuración.");
  cash.lockOpen(actor,input.sessionId());
  var lines=repo.items(id);stock.lockProducts(lines.stream().filter(l->l.productId()!=null).map(l->Long.parseLong(l.productId())).toList());
  lines.stream().filter(l->l.serviceId()!=null).map(l->Long.parseLong(l.serviceId())).distinct().sorted().forEach(repo::lockService);
  repo.customer(sale.ownerId()==null?null:Long.valueOf(sale.ownerId()));repo.patient(sale.ownerId()==null?null:Long.valueOf(sale.ownerId()),sale.petId()==null?null:Long.valueOf(sale.petId()));
  for(SaleItem line:lines){
   if(line.productId()!=null){
    var p=repo.product(Long.parseLong(line.productId()));if(!p.unit().equals(line.unit()))throw new PosError(409,"La unidad del producto cambió. Revisa la venta pendiente.");
    if(p.requiresPrescription()&&(!dispenseAllowed||sale.petId()==null||!line.prescriptionChecked()||line.prescriptionReference()==null||line.prescriptionReference().isBlank()))
     throw new PosError(dispenseAllowed?422:403,"La dispensación requiere permiso, paciente y verificación manual de receta con referencia.");
    for(var movement:stock.issueForSale(actor,UUID.randomUUID(),Long.parseLong(line.productId()),line.quantity(),"Venta #"+id))repo.allocation(Long.parseLong(line.id()),movement.id());
   }else if(!repo.service(Long.parseLong(line.serviceId())).active())throw new PosError(409,"El servicio está inactivo.");
  }
  cash.capture(actor,id,input.sessionId(),sale.total(),input.payments());repo.state(id,"PAID");
  ops.record(input.operationId(),actor,"SALE_PAY",id,hash);ops.event(actor,"SALE",id,"PAID",Map.of("sessionId",input.sessionId(),"total",sale.total()));return detail(id);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) Detail cancel(long actor,long id,Change input){
  stock.lockActor(actor);String hash=ops.hash(List.of(id,input));Long previous=ops.replay(input.operationId(),actor,"SALE_CANCEL",hash);if(previous!=null)return detail(previous);
  repo.lock(id);Sale sale=repo.sale(id);version(sale,input.expectedVersion());pending(sale);repo.state(id,"CANCELLED");
  ops.record(input.operationId(),actor,"SALE_CANCEL",id,hash);ops.event(actor,"SALE",id,"CANCELLED",input);return detail(id);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) Detail refund(long actor,long id,RefundInput input){
  stock.lockActor(actor);String hash=ops.hash(List.of(id,input));Long previous=ops.replay(input.operationId(),actor,"SALE_REFUND",hash);if(previous!=null)return detail(previous);
  repo.lock(id);Sale sale=repo.sale(id);version(sale,input.expectedVersion());
  if(!sale.state().equals("PAID"))throw new PosError(409,"Solo se reembolsa una venta pagada, una vez.");
  if(!sale.currency().equals(cash.currency()))throw new PosError(409,"La moneda no coincide con el turno.");
  cash.lockOpen(actor,input.sessionId());var allocations=repo.allocations(id);
  if(!com.vetmanager.common.validation.BusinessRules.distinct(input.returns().stream().map(PhysicalReturn::allocationId).toList()))throw new PosError(422,"Agrupa cada lote de origen en una fila.");
  stock.lockProducts(allocations.stream().map(a->Long.parseLong(a.productId())).toList());
  long refund=repo.refund(actor,id,input.sessionId(),input.reason());
  for(PhysicalReturn item:input.returns()){
   Allocation original=allocations.stream().filter(a->a.id().equals(Long.toString(item.allocationId()))).findFirst().orElseThrow(()->new PosError(422,"El lote de salida no pertenece a esta venta."));
   if(item.received().compareTo(original.quantity())>0||item.restock().compareTo(item.received())>0||item.restock().signum()>0&&!item.fit())
    throw new PosError(422,"Revisa la cantidad devuelta y confirma la aptitud para reintegrar.");
   String movement=null;
   if(item.restock().signum()>0)movement=stock.restockSale(actor,UUID.randomUUID(),Long.parseLong(original.productId()),Long.parseLong(original.batchId()),item.restock(),"Reembolso de venta #"+id).id();
   repo.returned(refund,item,movement);
  }
  cash.refund(actor,id,input.sessionId(),refund);repo.state(id,"REFUNDED");ops.record(input.operationId(),actor,"SALE_REFUND",id,hash);
  ops.event(actor,"SALE",id,"REFUNDED",input);return detail(id);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) ProductOption price(long actor,long product,PriceInput input){
  stock.lockActor(actor);stock.lockProducts(List.of(product));repo.product(product);Money.amount(input.price());repo.price(product,input);
  ops.event(actor,"PRICE",product,"CONFIGURE",input);return repo.product(product);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) ServiceOption service(long actor,Long id,ServiceInput input){
  stock.lockActor(actor);if(id!=null)repo.lockService(id);Money.amount(input.price());
  try{long key=repo.service(id,input);ops.event(actor,"SERVICE",key,"CONFIGURE",input);return repo.service(key);}
  catch(DataIntegrityViolationException ex){throw new PosError(409,"El código de servicio ya existe.");}
 }
 private void lockCatalog(List<Item> items){
  stock.lockProducts(items.stream().filter(i->i.kind()==Kind.PRODUCT).map(Item::catalogId).toList());
  items.stream().filter(i->i.kind()==Kind.SERVICE).map(Item::catalogId).distinct().sorted().forEach(repo::lockService);
 }
 private static void pending(Sale sale){if(!sale.state().equals("PENDING"))throw new PosError(409,"La venta está cerrada y se conserva; utiliza el proceso de reembolso.");}
 private static void version(Sale sale,long version){com.vetmanager.common.validation.BusinessRules.version(sale.version(),version,()->new PosError(409,"La venta cambió. Recarga antes de continuar."));}
}
