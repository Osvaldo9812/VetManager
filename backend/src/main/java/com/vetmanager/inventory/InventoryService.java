package com.vetmanager.inventory;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import com.vetmanager.inventory.InventoryDtos.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Profile("mysql")
class InventoryService{
    private final InventoryRepository repository;
    private final ZoneId zone;
    InventoryService(InventoryRepository repository,@Value("${vet.agenda.zone}")String zone){this.repository=repository;this.zone=ZoneId.of(zone);}
    @Transactional(readOnly=true)
    Context context(){return new Context(repository.categories(),repository.presentations(),repository.suppliers(),today(),zone.getId());}
    @Transactional(readOnly=true)
    List<Product> products(String q,ProductState state,int page){return repository.products(q,state,page,false,today());}
    @Transactional(readOnly=true)
    Detail detail(long product){return new Detail(repository.product(product,today()),repository.batches(product),
            repository.movements(product,null,0,50),repository.changes(product));}
    @Transactional(readOnly=true)
    List<InventoryMovement> movements(Long product,Long batch,int page){return repository.movements(product,batch,page,21);}
    @Transactional(readOnly=true)
    List<StockAlert> alerts(int days){return repository.alerts(today(),days);}

    @Transactional(isolation=Isolation.READ_COMMITTED)
    Product save(long actor,Long id,ProductInput input){
        repository.lockActor(actor);
        Product previous=null;
        if(id!=null){
            repository.lockProduct(id);previous=repository.product(id,today());
            com.vetmanager.common.validation.BusinessRules.version(previous.version(),input.version(),()->conflict("El producto cambió. Recarga el catálogo."));
            if(!previous.sku().equals(input.sku()))throw new InventoryException(422,"El SKU identifica al producto y se conserva.");
            if(repository.hasHistory(id)&&(!previous.unit().equals(input.unit().strip())||previous.lotControlled()!=input.lotControlled()))
                throw conflict("La unidad y el control de lote se conservan al existir movimientos o aplicaciones.");
        }
        if(input.presentationId()!=null){
            ProductPresentation presentation=repository.presentations().stream().filter(item->item.id().equals(input.presentationId().toString()))
                    .findFirst().orElseThrow(()->new InventoryException(422,"Selecciona una presentación válida."));
            if(!presentation.unit().equals(input.unit().strip()))throw new InventoryException(422,"La unidad debe coincidir con la presentación.");
        }
        try{
            if(id==null)id=repository.create(actor,input);else repository.update(actor,id,input);
        }catch(DataIntegrityViolationException ex){throw new InventoryException(422,"Revisa el SKU, la categoría y la presentación.");}
        Product result=repository.product(id,today());
        repository.audit(actor,"PRODUCT",id,previous,result,input.reason());
        return result;
    }
    @Transactional
    void category(long actor,CategoryInput input){
        try{repository.category(actor,input);}catch(DataIntegrityViolationException ex){throw conflict("La categoría ya existe.");}
    }
    @Transactional
    void presentation(long actor,PresentationInput input){
        try{repository.presentation(actor,input);}catch(DataIntegrityViolationException ex){throw conflict("La presentación ya existe.");}
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    Supplier supplier(long actor,Long id,SupplierInput input){
        repository.lockActor(actor);
        Supplier previous=id==null?null:repository.supplier(id,true);
        if(previous!=null)com.vetmanager.common.validation.BusinessRules.version(previous.version(),input.version(),()->conflict("El proveedor cambió. Recarga el catálogo."));
        try{id=repository.supplier(actor,id,input);}catch(DataIntegrityViolationException ex){throw conflict("El nombre de proveedor ya existe.");}
        Supplier result=repository.supplier(id,false);repository.audit(actor,"SUPPLIER",id,previous,result,input.reason());return result;
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    ProductBatch batch(long actor,BatchInput input){
        repository.lockActor(actor);repository.lockProduct(input.productId());
        if(!repository.product(input.productId(),today()).active())throw conflict("El producto está inactivo.");
        if(input.expiresAt().getYear()<1000||input.expiresAt().getYear()>9998)throw new InventoryException(422,"Usa una fecha de caducidad válida.");
        long id;
        try{id=repository.createBatch(actor,input);}catch(DataIntegrityViolationException ex){throw conflict("El código de lote ya existe para este producto.");}
        ProductBatch result=repository.batch(input.productId(),id);
        repository.audit(actor,"BATCH",id,null,result,"Alta de lote propio");
        return result;
    }
    @Transactional(readOnly=true)
    byte[] export(String q,ProductState state){
        var csv=new StringBuilder("\uFEFFSKU,Producto,Unidad,Total,Disponible,Minimo,Estado\r\n");
        for(Product product:repository.products(q,state,0,true,today())){
            csv.append(cell(product.sku())).append(',').append(cell(product.name())).append(',').append(cell(product.unit())).append(',')
                .append(product.total().toPlainString()).append(',').append(product.available().toPlainString()).append(',')
                .append(product.minimum().toPlainString()).append(',').append(cell(product.active()?"Activo":"Inactivo")).append("\r\n");
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }
    private static String cell(String value){
        String stripped=value.stripLeading();
        if(!stripped.isEmpty()&&"=+-@".indexOf(stripped.charAt(0))>=0)value="'"+value;
        return "\""+value.replace("\"","\"\"")+"\"";
    }
    private LocalDate today(){return LocalDate.now(zone);}
    private static InventoryException conflict(String message){return new InventoryException(409,message);}
}
