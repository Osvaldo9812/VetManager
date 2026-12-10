package com.vetmanager.billing;
import java.math.*;import java.util.*;
import com.fasterxml.jackson.databind.*;import com.fasterxml.jackson.databind.node.*;
import com.vetmanager.billing.BillingDtos.*;import com.vetmanager.sales.FiscalSaleReader.Snapshot;
import org.springframework.context.annotation.Profile;import org.springframework.stereotype.Component;
@Component @Profile("mysql")
class FiscalSnapshotBuilder{
 private final SatCatalogs catalogs;private final ObjectMapper json;
 FiscalSnapshotBuilder(SatCatalogs catalogs,ObjectMapper json){this.catalogs=catalogs;this.json=json;}
 JsonNode build(Snapshot sale,Issuer issuer,Client client,Draft input){
  if(!sale.currency().equals("MXN"))throw error("La integración inicial solo concilia MXN.");
  if(sale.ownerId()!=null&&!sale.ownerId().equals(client.ownerId()))throw error("El perfil fiscal debe corresponder al propietario de la venta.");
  catalogs.fiscal(issuer.fiscal());catalogs.fiscal(client.fiscal());catalogs.usage(client.fiscal(),client.usage());
  catalogs.require("c_FormaPago",input.paymentForm());if(input.paymentForm().equals("99"))throw error("La venta pagada PUE requiere forma de pago definida.");
  if(input.concepts().size()!=sale.items().size()||input.concepts().stream().map(ConceptInput::saleItemId).distinct().count()!=input.concepts().size())throw error("Clasifica exactamente una vez cada concepto de la venta.");
  ObjectNode root=json.createObjectNode();root.put("schema","VetManagerFiscalRequest/1");root.put("cfdiVersion","4.0");root.put("type","I");root.put("currency","MXN");root.put("paymentMethod","PUE");root.put("paymentForm",input.paymentForm());root.put("exportation","01");
  root.set("issuer",json.valueToTree(issuer));root.set("client",json.valueToTree(client));root.put("saleId",sale.id());root.put("saleVersion",sale.version());root.set("catalog",catalogs.metadata());
  ArrayNode concepts=root.putArray("concepts");BigDecimal subtotal=BigDecimal.ZERO,discount=BigDecimal.ZERO;var groups=new TreeMap<String,BigDecimal>();
  for(ConceptInput item:input.concepts()){
   var line=sale.items().stream().filter(l->l.id().equals(Long.toString(item.saleItemId()))).findFirst().orElseThrow(()->error("El concepto no pertenece a la venta."));
   var key=catalogs.require("c_ClaveProdServ",item.productServiceKey());catalogs.require("c_ClaveUnidad",item.unitKey());catalogs.require("c_ObjetoImp",item.taxObject());
   if(!key.path("complement").isMissingNode()&&!key.path("complement").isNull()&&!key.path("complement").asText().isBlank())throw error("La clave exige complemento fuera del alcance inicial.");
   BigDecimal gross=line.quantity().multiply(item.unitValue()).setScale(6,RoundingMode.HALF_UP),base=gross.subtract(item.discount());
   if(base.signum()<0)throw error("El descuento fiscal supera el importe del concepto.");
   if(item.taxObject().equals("01")&&!item.taxes().isEmpty()||item.taxObject().equals("02")&&item.taxes().isEmpty())throw error("El objeto de impuesto y su desglose no coinciden.");
   if(item.taxes().stream().map(t->t.direction()+":"+t.tax()).distinct().count()!=item.taxes().size())throw error("No dupliques el mismo impuesto y dirección en un concepto.");
   ObjectNode c=concepts.addObject();c.put("saleItemId",line.id());c.put("description",line.name());c.put("productServiceKey",item.productServiceKey());c.put("unitKey",item.unitKey());c.put("taxObject",item.taxObject());c.put("quantity",line.quantity().toPlainString());c.put("unitValue",item.unitValue().toPlainString());c.put("gross",gross.toPlainString());c.put("discount",item.discount().toPlainString());
   BigDecimal lineTotal=base;ArrayNode taxes=c.putArray("taxes");
   for(TaxInput tax:item.taxes()){
    catalogs.rate(tax);BigDecimal amount=tax.factor()==Factor.EXENTO?BigDecimal.ZERO:base.multiply(tax.rate()).setScale(6,RoundingMode.HALF_UP);
    String group=tax.direction()+":"+tax.tax()+":"+tax.factor()+":"+tax.rate();
    groups.merge(group,amount,BigDecimal::add);lineTotal=lineTotal.add(tax.direction()==TaxDirection.TRANSFER?amount:amount.negate());
    ObjectNode t=taxes.addObject();t.setAll((ObjectNode)json.valueToTree(tax));t.put("base",base.toPlainString());t.put("amount",amount.toPlainString());
   }
   if(lineTotal.setScale(2,RoundingMode.HALF_UP).compareTo(line.total())!=0)throw error("El desglose fiscal no concilia con el total pagado de la línea "+line.id()+".");
   subtotal=subtotal.add(gross);discount=discount.add(item.discount());
  }
  BigDecimal total=subtotal.setScale(2,RoundingMode.HALF_UP).subtract(discount.setScale(2,RoundingMode.HALF_UP));
  for(var entry:groups.entrySet())total=total.add(entry.getKey().startsWith("TRANSFER:")?entry.getValue().setScale(2,RoundingMode.HALF_UP):entry.getValue().setScale(2,RoundingMode.HALF_UP).negate());
  if(total.signum()<0||total.compareTo(sale.total())!=0)throw error("Los totales fiscales no concilian con la venta cobrada. Revisa bases, descuentos y redondeos.");
  root.put("subtotal",subtotal.setScale(2,RoundingMode.HALF_UP).toPlainString());root.put("discount",discount.setScale(2,RoundingMode.HALF_UP).toPlainString());root.put("total",total.toPlainString());return root;
 }
 private static BillingError error(String message){return new BillingError(422,"FISCAL_RECONCILIATION",message);}
}
