package com.vetmanager.billing;
import java.security.*;import java.util.*;
import com.fasterxml.jackson.databind.*;import com.fasterxml.jackson.databind.node.ObjectNode;
import com.vetmanager.billing.BillingDtos.*;import com.vetmanager.billing.pac.*;import com.vetmanager.inventory.InventoryStock;import com.vetmanager.sales.FiscalSaleReader;
import org.springframework.context.annotation.Profile;import org.springframework.dao.DataIntegrityViolationException;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.*;
@Service @Profile("mysql")
class BillingService{
 private final BillingRepository repo;private final SatCatalogs catalogs;private final PacAdapter pac;private final InventoryStock actors;private final FiscalSaleReader sales;private final FiscalSnapshotBuilder builder;private final ObjectMapper json;
 BillingService(BillingRepository repo,SatCatalogs catalogs,PacAdapter pac,InventoryStock actors,FiscalSaleReader sales,FiscalSnapshotBuilder builder,ObjectMapper json){this.repo=repo;this.catalogs=catalogs;this.pac=pac;this.actors=actors;this.sales=sales;this.builder=builder;this.json=json;}
 @Transactional(readOnly=true) List<com.vetmanager.sales.FiscalSaleReader.OwnerChoice> owners(String q){return sales.owners(q);}
 @Transactional(readOnly=true) List<com.vetmanager.sales.Sale> sales(String q,int page){return sales.paidSales(q,page);}
 @Transactional(readOnly=true) com.vetmanager.sales.FiscalSaleReader.Snapshot sale(long id){return sales.paid(id);}
 @Transactional(readOnly=true) Context context(){var c=pac.capabilities();return new Context(c.name(),c.environment(),c.enabled(),c.productionReady(),"PRUEBAS LOCALES: sin validez fiscal. Producción requiere PAC autorizado, CSD y homologación; no está habilitada.",repo.issuer(),catalogs.options());}
 @Transactional(readOnly=true) List<Client> clients(String q,int page){return repo.clients(q,page);}
 @Transactional(readOnly=true) List<Invoice> invoices(String state,int page){return repo.invoices(state,page);}
 @Transactional(readOnly=true) Detail detail(long id){return new Detail(repo.invoice(id),repo.snapshot(id),repo.operations(id),repo.documents(id),repo.events(id));}
 @Transactional(readOnly=true) List<JsonNode> catalog(String name,String q){return catalogs.search(name,q);}
 @Transactional(isolation=Isolation.READ_COMMITTED) Issuer issuer(long actor,IssuerInput input){
  actors.lockActor(actor);repo.lockIssuer();Issuer before=repo.issuer();catalogs.fiscal(input.fiscal());repo.issuer(actor,input);var audit=new LinkedHashMap<String,Object>();audit.put("reason",input.reason());audit.put("before",before);audit.put("after",repo.issuer());repo.event(actor,"ISSUER",1,"UPDATE",null,audit);return repo.issuer();
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) Client client(long actor,Long id,ProfileInput input){
  actors.lockActor(actor);if(id!=null)repo.lockClient(id);Client before=id==null?null:repo.client(id);catalogs.fiscal(input.fiscal());catalogs.usage(input.fiscal(),input.usage());
  try{long key=repo.client(actor,id,input);var audit=new LinkedHashMap<String,Object>();audit.put("reason",input.reason());audit.put("before",before);audit.put("after",repo.client(key));repo.event(actor,"CLIENT",key,"UPDATE",null,audit);return repo.client(key);}
  catch(DataIntegrityViolationException e){throw new BillingError(409,"FISCAL_CLIENT_DUPLICATE","Ya existe ese RFC para el propietario.");}
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) Detail create(long actor,Draft input){
  actors.lockActor(actor);String hash=hash(repo.encode(input));Long previous=replay(input.operationId(),actor,"CREATE",hash);if(previous!=null)return detail(previous);
  repo.lockIssuer();Issuer issuer=repo.issuer();if(issuer==null)throw new BillingError(422,"FISCAL_ISSUER_REQUIRED","Configura los datos del emisor antes de preparar el comprobante.");
  repo.lockClient(input.clientId());Client client=repo.client(input.clientId());if(!client.active())throw new BillingError(422,"FISCAL_CLIENT_INACTIVE","El perfil fiscal está inactivo.");
  JsonNode snapshot=builder.build(sales.paid(input.saleId()),issuer,client,input);long id;
  try{id=repo.invoice(actor,input.saleId(),input.clientId(),pac.capabilities().environment(),pac.capabilities().name(),snapshot,hash(repo.encode(snapshot)));
   repo.operation(input.operationId(),id,actor,"CREATE",hash,json.valueToTree(input),true);}
  catch(DataIntegrityViolationException e){throw new BillingError(409,"FISCAL_DUPLICATE","La venta ya tiene un comprobante activo o la clave está en uso.");}
  repo.event(actor,"INVOICE",id,"CREATED",null,Map.of("reason",input.reason(),"environment",pac.capabilities().environment(),"catalogRelease",catalogs.release()));return detail(id);
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) Detail command(long actor,long id,Command input,String type){return enqueue(actor,id,input.operationId(),input.expectedVersion(),type,json.valueToTree(input));}
 @Transactional(isolation=Isolation.READ_COMMITTED) Detail cancel(long actor,long id,Cancellation input){
  if(input.motive().equals("01")&&(input.replacementUuid()==null||input.replacementUuid().isBlank()))throw new BillingError(422,"FISCAL_REPLACEMENT_REQUIRED","El motivo 01 requiere UUID del CFDI sustituto.");
  if(!input.motive().equals("01")&&input.replacementUuid()!=null)throw new BillingError(422,"FISCAL_REPLACEMENT_UNEXPECTED","La sustitución se registra con motivo 01.");
  return enqueue(actor,id,input.operationId(),input.expectedVersion(),"CANCEL",json.valueToTree(input));
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) Detail discard(long actor,long id,Command input){
  actors.lockActor(actor);String hash=hash(id+":"+repo.encode(input));Long previous=replay(input.operationId(),actor,"VOID",hash);if(previous!=null)return detail(previous);
  repo.lock(id);Invoice invoice=repo.invoice(id);
  if(invoice.version()!=input.expectedVersion()||repo.busy(id)||invoice.uuid()!=null||!Set.of("DRAFT","REJECTED").contains(invoice.state()))throw new BillingError(409,"FISCAL_VOID_STATE","Solo se archiva un borrador o rechazo definitivo sin solicitud activa ni UUID.");
  repo.state(id,"VOID");repo.operation(input.operationId(),id,actor,"VOID",hash,json.valueToTree(input),true);repo.event(actor,"INVOICE",id,"LOCAL_VOID",null,Map.of("reason",input.reason()));return detail(id);
 }
 private Detail enqueue(long actor,long id,UUID key,long version,String type,JsonNode input){
  actors.lockActor(actor);String hash=hash(id+":"+repo.encode(input));Long previous=replay(key,actor,type,hash);if(previous!=null)return detail(previous);
  repo.lock(id);Invoice invoice=repo.invoice(id);
  if(!pac.capabilities().enabled()||pac.capabilities().environment().equals("LIVE")&&!pac.capabilities().productionReady())throw new BillingError(503,"PAC_NOT_CONFIGURED","No hay un PAC de producción configurado. No se envió ninguna solicitud.");
  if(!invoice.provider().equals(pac.capabilities().name())||!invoice.environment().equals(pac.capabilities().environment()))throw new BillingError(409,"FISCAL_PROVIDER_MISMATCH","El comprobante pertenece a otro proveedor o ambiente.");
  com.vetmanager.common.validation.BusinessRules.version(invoice.version(),version,()->new BillingError(409,"FISCAL_VERSION","El comprobante cambió. Recarga antes de continuar."));
  if(repo.busy(id))throw new BillingError(409,"FISCAL_BUSY","Ya existe una solicitud fiscal en curso.");
  if(type.equals("STAMP")&&!Set.of("DRAFT","REJECTED").contains(invoice.state()))throw new BillingError(409,"FISCAL_STAMP_STATE","Solo se envía un borrador o rechazo definitivo. Un resultado incierto debe consultarse primero.");
  if(type.equals("CANCEL")&&!Set.of("TEST_VALIDATED","STAMPED").contains(invoice.state()))throw new BillingError(409,"FISCAL_CANCEL_STATE","El comprobante no admite solicitar cancelación en su estado actual.");
  if(type.equals("STATUS")&&Set.of("DRAFT","VOID").contains(invoice.state()))throw new BillingError(409,"FISCAL_STATUS_STATE","Todavía no hay una solicitud enviada que consultar.");
  if(type.equals("STAMP"))sales.paid(Long.parseLong(invoice.saleId()));
  ObjectNode data=json.createObjectNode();data.set("input",input);data.put("previousState",invoice.state());
  try{repo.operation(key,id,actor,type,hash,data,false);}catch(DataIntegrityViolationException e){throw new BillingError(409,"FISCAL_BUSY","La clave o solicitud ya está en curso.");}
  repo.state(id,type.equals("STATUS")?invoice.state():"QUEUED");repo.event(actor,"INVOICE",id,type+"_REQUESTED",null,Map.of("operationId",key.toString(),"reason",input.path("reason").asText()));return detail(id);
 }
 private Long replay(UUID key,long actor,String type,String hash){
  var previous=repo.operation(key);if(previous.isEmpty())return null;var p=previous.get();
  if(p.actor()!=actor||!p.type().equals(type)||!p.hash().equals(hash))throw new BillingError(409,"FISCAL_IDEMPOTENCY","La clave ya se utilizó con otros datos.");return p.invoice();
 }
 @Transactional(readOnly=true) Download document(long id,long document){
  Invoice invoice=repo.invoice(id);var stored=repo.document(id,document);
  if(!stored.hash().equals(hash(stored.bytes())))throw new BillingError(503,"FISCAL_DOCUMENT_INTEGRITY","El documento no supera la verificación de integridad.");return new Download(stored.bytes(),stored.type(),invoice.environment().equals("TEST"));
 }
 static String hash(String value){return hash(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));}
 static String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
}
