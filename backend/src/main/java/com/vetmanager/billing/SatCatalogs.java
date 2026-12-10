package com.vetmanager.billing;
import java.math.BigDecimal;import java.time.*;import java.util.*;
import com.fasterxml.jackson.databind.*;import com.fasterxml.jackson.databind.node.*;
import org.springframework.beans.factory.annotation.Value;import org.springframework.context.annotation.Profile;import org.springframework.core.io.ClassPathResource;import org.springframework.stereotype.Component;
import com.vetmanager.billing.BillingDtos.*;
@Component @Profile("mysql")
class SatCatalogs{
 private static JsonNode loaded;private final JsonNode data;private final Map<String,Map<String,JsonNode>> indexes=new HashMap<>();private final ZoneId zone;
 SatCatalogs(ObjectMapper json,@Value("${vet.agenda.zone}")String zone){
  this.zone=ZoneId.of(zone);synchronized(SatCatalogs.class){if(loaded==null)try(var in=new ClassPathResource("fiscal/sat-catalogs.json").getInputStream()){loaded=json.readTree(in);}catch(java.io.IOException e){throw new IllegalStateException("No se pudo cargar el catálogo SAT verificado.",e);}data=loaded;}
  for(var names=data.path("catalogs").fieldNames();names.hasNext();){String name=names.next();var index=new HashMap<String,JsonNode>();for(JsonNode row:data.path("catalogs").path(name))index.put(row.path("code").asText(),row);indexes.put(name,index);}
 }
 LocalDate today(){return LocalDate.now(zone);}
 String release(){return data.path("release").asText();}
 String sourceHash(){return data.path("sha256").asText();}
 JsonNode metadata(){ObjectNode result=JsonNodeFactory.instance.objectNode();for(String key:List.of("source","sha256","retrievedOn","release"))result.set(key,data.path(key));return result;}
 JsonNode options(){
  ObjectNode result=(ObjectNode)metadata();for(String name:List.of("c_RegimenFiscal","c_UsoCFDI","c_FormaPago","c_ObjetoImp")){
   ArrayNode rows=result.putArray(name);for(JsonNode row:data.path("catalogs").path(name))if(active(row))rows.add(row);
  }return result;
 }
 List<JsonNode> search(String catalog,String q){
  if(!Set.of("c_ClaveProdServ","c_ClaveUnidad").contains(catalog))throw error("El catálogo no admite búsqueda.");
  String needle=q.strip().toLowerCase(Locale.ROOT);
  return indexes.get(catalog).values().stream().filter(this::active).filter(r->r.path("code").asText().contains(needle)||r.path("name").asText().toLowerCase(Locale.ROOT).contains(needle))
   .sorted(Comparator.comparing(r->r.path("code").asText())).limit(50).toList();
 }
 JsonNode require(String catalog,String code){
  JsonNode value=indexes.getOrDefault(catalog,Map.of()).get(code);if(value==null||!active(value))throw error("La clave "+code+" no está vigente en "+catalog+" del catálogo instalado.");return value;
 }
 void fiscal(FiscalData input){
  if(input.rfc().equals("XAXX010101000")||input.rfc().equals("XEXX010101000"))throw error("La etapa inicial no admite RFC genérico ni extranjero.");
  JsonNode regime=require("c_RegimenFiscal",input.regime());require("c_CodigoPostal",input.postalCode());
  if(!regime.path(input.rfc().length()==13?"individual":"company").asBoolean())throw error("El régimen no corresponde al tipo de persona del RFC.");
 }
 void usage(FiscalData fiscal,String usage){
  JsonNode row=require("c_UsoCFDI",usage);
  boolean linked=false;for(JsonNode regime:row.path("regimes"))if(regime.asText().equals(fiscal.regime()))linked=true;
  if(!linked||!row.path(fiscal.rfc().length()==13?"individual":"company").asBoolean())throw error("El uso CFDI no corresponde al régimen y tipo de persona.");
 }
 void rate(TaxInput input){
  if(input.factor()==Factor.EXENTO){if(input.rate()!=null||input.direction()!=TaxDirection.TRANSFER||!input.tax().equals("002"))throw error("Exento se admite como traslado de IVA sin tasa.");return;}
  if(input.rate()==null)throw error("Indica la tasa del impuesto.");
  String tax=switch(input.tax()){case "001"->"ISR";case "002"->"IVA";default->"IEPS";};
  for(JsonNode row:data.path("rates")){
   if(!active(row)||!row.path("tax").asText().equals(tax)||!row.path("factor").asText().equals("Tasa")||!row.path(input.direction()==TaxDirection.TRANSFER?"transfer":"withholding").asBoolean())continue;
   BigDecimal max=row.path("max").decimalValue();
   if(row.path("kind").asText().equals("Fijo")&&input.rate().compareTo(max)==0)return;
   if(row.path("kind").asText().equals("Rango")&&input.rate().compareTo(row.path("min").decimalValue())>=0&&input.rate().compareTo(max)<=0)return;
  }throw error("La tasa no coincide con c_TasaOCuota para el impuesto y dirección capturados.");
 }
 private boolean active(JsonNode row){
  String from=row.path("from").asText(""),until=row.path("until").asText("");
  return (from.isEmpty()||!today().isBefore(LocalDate.parse(from)))&&(until.isEmpty()||today().isBefore(LocalDate.parse(until)));
 }
 private static BillingError error(String message){return new BillingError(422,"FISCAL_CATALOG",message);}
}
