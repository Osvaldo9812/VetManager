package com.vetmanager.billing;
import java.math.BigDecimal;import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vetmanager.billing.BillingDtos.*;import com.vetmanager.billing.pac.*;
import com.vetmanager.sales.FiscalSaleReader.Snapshot;import com.vetmanager.sales.SaleItem;
import org.junit.jupiter.api.Test;import static org.assertj.core.api.Assertions.*;
class FiscalRulesTest{
 private final ObjectMapper json=new ObjectMapper().findAndRegisterModules();
 private final SatCatalogs catalogs=new SatCatalogs(json,"America/Mexico_City");
 @Test void validatesCurrentUsageCompatibilityInsteadOfHistoricSchemaCodes(){
  var salaried=new FiscalData("AAAA010101AAA","Persona ficticia","01000","605");
  assertThatThrownBy(()->catalogs.usage(salaried,"G03")).isInstanceOf(BillingError.class);
  assertThatCode(()->catalogs.usage(salaried,"S01")).doesNotThrowAnyException();
  assertThatThrownBy(()->catalogs.require("c_UsoCFDI","P01")).isInstanceOf(BillingError.class);
 }
 @Test void reconcilesExplicitVatWithoutAssumingVeterinaryTaxTreatment(){
  var line=new SaleItem("1","SERVICE",null,"1","Concepto ficticio","servicio",new BigDecimal("1"),new BigDecimal("116"),new BigDecimal("116"),BigDecimal.ZERO,new BigDecimal("116"),null,null,false);
  var sale=new Snapshot("1","1","MXN",new BigDecimal("116"),1,List.of(line));
  var issuer=new Issuer(new FiscalData("AAA010101AAA","Emisor ficticio","01000","601"),0);
  var client=new Client("1","1",new FiscalData("AAAA010101AAA","Receptor ficticio","01000","612"),"G03",null,true,0);
  var concept=new ConceptInput(1,"01010101","E48","02",new BigDecimal("100"),BigDecimal.ZERO,List.of(new TaxInput(TaxDirection.TRANSFER,"002",Factor.TASA,new BigDecimal("0.16"))));
  var draft=new Draft(UUID.randomUUID(),1,1,"01",true,"Prueba",List.of(concept));
  assertThat(new FiscalSnapshotBuilder(catalogs,json).build(sale,issuer,client,draft).path("total").asText()).isEqualTo("116.00");
  assertThatThrownBy(()->catalogs.rate(new TaxInput(TaxDirection.TRANSFER,"002",Factor.TASA,new BigDecimal("0.25")))).isInstanceOf(BillingError.class);
 }
 @Test void productionCannotRunWithoutAnImplementedAuthorizedProvider(){
  var pac=new ProductionPacUnavailable();assertThat(pac.capabilities().enabled()).isFalse();
  assertThatThrownBy(()->pac.execute(null)).isInstanceOf(PacFailure.class);
 }
}
