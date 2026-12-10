package com.vetmanager.inventory;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
/** Shared supplier identity; procurement and warehouse use the same catalog. */
@Service @Profile("mysql")
public class SupplierDirectory{
 private final InventoryRepository repository;private final InventoryService service;
 SupplierDirectory(InventoryRepository repository,InventoryService service){this.repository=repository;this.service=service;}
 @Transactional(readOnly=true) public List<Supplier> all(){return repository.suppliers();}
 @Transactional(readOnly=true) public Supplier get(long id){return repository.supplier(id,false);}
 public Supplier save(long actor,Long id,SupplierInput input){return service.supplier(actor,id,input);}
}
