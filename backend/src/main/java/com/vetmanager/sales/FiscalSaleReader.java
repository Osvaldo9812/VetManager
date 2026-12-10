package com.vetmanager.sales;
import java.math.BigDecimal;import java.util.List;import com.fasterxml.jackson.annotation.JsonFormat;
import org.springframework.context.annotation.Profile;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;
/** Minimal commercial contract: no clinical record or payment credentials leave Sales. */
@Service @Profile("mysql")
public class FiscalSaleReader{
 public record Snapshot(String id,String ownerId,String currency,@JsonFormat(shape=JsonFormat.Shape.STRING)BigDecimal total,long version,List<SaleItem> items){}
 private final SaleRepository repo;FiscalSaleReader(SaleRepository repo){this.repo=repo;}
 public record OwnerChoice(String id,String name){}
 @Transactional(readOnly=true) public java.util.List<OwnerChoice> owners(String q){return repo.customers(q).stream().map(c->new OwnerChoice(c.id(),c.name())).toList();}
 @Transactional(readOnly=true) public java.util.List<Sale> paidSales(String q,int page){return repo.sales(q,"PAID",page);}
 @Transactional(readOnly=true) public Snapshot paid(long id){
  Sale sale=repo.sale(id);if(!sale.state().equals("PAID"))throw new PosError(409,"La venta debe estar pagada y no reembolsada.");
  return new Snapshot(sale.id(),sale.ownerId(),sale.currency(),sale.total(),sale.version(),repo.items(id));
 }
}
