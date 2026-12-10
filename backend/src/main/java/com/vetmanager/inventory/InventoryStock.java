package com.vetmanager.inventory;



import java.math.BigDecimal;

import java.nio.charset.StandardCharsets;

import java.security.MessageDigest;

import java.security.NoSuchAlgorithmException;

import java.time.LocalDate;

import java.time.ZoneId;

import java.util.ArrayList;

import java.util.HexFormat;

import java.util.List;

import java.util.UUID;

import com.vetmanager.inventory.InventoryDtos.*;

import org.springframework.beans.factory.annotation.Value;

import org.springframework.context.annotation.Profile;

import org.springframework.dao.DataIntegrityViolationException;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.*;



@Service

@Profile("mysql")

public class InventoryStock{

    private static final BigDecimal MAX=com.vetmanager.common.validation.DecimalRules.MAX_QUANTITY;

    private final InventoryRepository repository;

    private final ZoneId zone;

    InventoryStock(InventoryRepository repository,@Value("${vet.agenda.zone}")String zone){this.repository=repository;this.zone=ZoneId.of(zone);}



    /** Clinical callers acquire the actor lock before locking their consultation or product. */

    public void lockActor(long actor){repository.lockActor(actor);}



    @Transactional(isolation=Isolation.READ_COMMITTED)

    List<InventoryMovement> entry(long actor,Entry input){
        validateQuantity(input.quantity());

        Product product=begin(actor,input.productId());

        String hash=fingerprint("ENTRY",input.productId(),input.batchId(),input.quantity(),input.supplierId(),null,null,input.reason());

        if(replayed(input.operationId(),actor,hash))return repository.operationMovements(input.operationId());

        if(!product.active())throw conflict("El producto está inactivo.");

        long batchId;

        if(input.batchId()==null){

            if(product.lotControlled())throw new InventoryException(422,"Selecciona un lote propio.");

            batchId=repository.noLot(actor,input.productId());

        }else batchId=input.batchId();

        Supplier supplier=null;

        if(input.supplierId()!=null){

            supplier=repository.supplier(input.supplierId(),false);

            if(!supplier.active())throw new InventoryException(422,"Selecciona un proveedor activo.");

        }

        ProductBatch batch=repository.lockBalance(input.productId(),batchId);

        operation(input.operationId(),actor,"ENTRY",hash);

        move(input.operationId(),actor,product,batch,"ENTRY",input.quantity(),input.reason(),supplier,null);

        return repository.operationMovements(input.operationId());

    }



    @Transactional(isolation=Isolation.READ_COMMITTED)

    List<InventoryMovement> out(long actor,Out input){
        validateQuantity(input.quantity());

        Product product=begin(actor,input.productId());

        String hash=fingerprint(input.purpose().name(),input.productId(),input.batchId(),input.quantity(),null,null,null,input.reason());

        if(replayed(input.operationId(),actor,hash))return repository.operationMovements(input.operationId());

        if(input.purpose()!=Purpose.DISPOSAL&&!product.active())throw conflict("El producto está inactivo.");

        List<Allocation> allocations;

        if(input.batchId()!=null){

            ProductBatch batch=repository.lockBalance(input.productId(),input.batchId());

            if(input.purpose()!=Purpose.DISPOSAL)usable(batch);

            if(batch.quantity().compareTo(input.quantity())<0)throw conflict("Existencias insuficientes en el lote seleccionado.");

            allocations=List.of(new Allocation(batch.id(),batch.code(),batch.expiresAt(),input.quantity()));

        }else{

            if(input.purpose()==Purpose.DISPOSAL)throw new InventoryException(422,"Selecciona el lote que se retira por baja.");

            allocations=allocate(product,input.quantity());

        }

        operation(input.operationId(),actor,input.purpose().name(),hash);

        for(Allocation allocation:allocations){

            ProductBatch batch=repository.lockBalance(input.productId(),Long.parseLong(allocation.batchId()));

            move(input.operationId(),actor,product,batch,input.purpose().name(),allocation.quantity().negate(),input.reason(),null,null);

        }

        return repository.operationMovements(input.operationId());

    }



    @Transactional(isolation=Isolation.READ_COMMITTED)

    List<InventoryMovement> adjust(long actor,StockAdjustment input){

        Product product=begin(actor,input.productId());

        String hash=fingerprint("ADJUSTMENT",input.productId(),input.batchId(),input.counted(),null,input.expectedVersion(),null,input.reason());

        if(replayed(input.operationId(),actor,hash))return repository.operationMovements(input.operationId());

        ProductBatch batch=repository.lockBalance(input.productId(),input.batchId());

        if(batch.version()!=input.expectedVersion())throw conflict("El saldo cambió desde el conteo. Recarga el lote antes de ajustar.");

        BigDecimal delta=input.counted().subtract(batch.quantity());

        if(delta.signum()==0)throw new InventoryException(422,"El conteo coincide con las existencias.");

        operation(input.operationId(),actor,"ADJUSTMENT",hash);

        move(input.operationId(),actor,product,batch,"ADJUSTMENT",delta,input.reason(),null,null);

        return repository.operationMovements(input.operationId());

    }



    @Transactional(readOnly=true)

    List<Allocation> suggest(long product,BigDecimal quantity){

        return allocate(repository.product(product,today()),quantity);

    }



    /** Inventory-only sale withdrawal, intended to join the caller's commercial transaction. */

    @Transactional(isolation=Isolation.READ_COMMITTED)

    public List<InventoryMovement> issueForSale(long actor,UUID operation,long product,BigDecimal quantity,String reason){

        validateQuantity(quantity);

        if(operation==null||reason==null||reason.isBlank()||reason.length()>255)throw new InventoryException(422,"Completa la identificación y motivo de salida.");

        return out(actor,new Out(operation,product,null,Purpose.SALE,quantity,reason));

    }



    /** The application and its warehouse withdrawal share a single transaction. */

    @Transactional(isolation=Isolation.READ_COMMITTED)

    public void consumeClinical(long actor,long application,long productId,long batchId,BigDecimal quantity){

        validateQuantity(quantity);

        Product product=begin(actor,productId);

        var previous=repository.clinicalOperation(application);

        if(previous.isPresent())throw conflict("La aplicación ya tiene un movimiento de inventario.");

        if(!product.active())throw conflict("El producto está inactivo.");

        ProductBatch batch=repository.lockBalance(productId,batchId);

        if(!batch.origin().equals("PROPIO"))throw new InventoryException(422,"La aplicación requiere un lote propio.");

        usable(batch);

        if(batch.quantity().compareTo(quantity)<0)throw conflict("Existencias insuficientes para la aplicación.");

        UUID operation=UUID.randomUUID();

        String reason="Aplicación clínica #"+application;

        operation(operation,actor,"CLINICAL",fingerprint("CLINICAL",productId,batchId,quantity,null,null,application,reason));

        move(operation,actor,product,batch,"CLINICAL",quantity.negate(),reason,null,application);

    }



    /** Procurement locks all products in ascending order before moving any stock. */

    public void lockProducts(java.util.Collection<Long> products){products.stream().distinct().sorted().forEach(repository::lockProduct);}



    @Transactional(isolation=Isolation.READ_COMMITTED)

    public InventoryMovement receivePurchase(long actor,UUID operation,long productId,long supplier,String code,LocalDate expiry,BigDecimal quantity,String reason){

        Product product=begin(actor,productId);validateQuantity(quantity);

        Long batch=null;

        if(product.lotControlled()){

            if(code==null||code.isBlank()||code.length()>80||expiry==null||expiry.isBefore(today())||expiry.getYear()>9998)

                throw new InventoryException(422,"Indica lote propio y caducidad vigente para recibir mercancía.");

            var found=repository.batches(productId).stream().filter(item->item.origin().equals("PROPIO")&&item.code().equalsIgnoreCase(code.strip())).findFirst();

            if(found.isPresent()){

                if(!expiry.equals(found.get().expiresAt()))throw conflict("La caducidad no coincide con el lote existente.");

                batch=Long.parseLong(found.get().id());

            }else{

                try{batch=repository.createBatch(actor,new BatchInput(productId,code.strip(),expiry));}

                catch(DataIntegrityViolationException ex){throw conflict("El código de lote ya está registrado con otro origen. Revisa el catálogo.");}

            }

        }else if((code!=null&&!code.isBlank())||expiry!=null)throw new InventoryException(422,"El producto no controla lotes. Recibe en su unidad base sin código ni caducidad.");

        return entry(actor,new Entry(operation,productId,batch,supplier,quantity,reason)).getFirst();

    }

    @Transactional(isolation=Isolation.READ_COMMITTED)

    public InventoryMovement returnPurchase(long actor,UUID operation,long product,long batch,BigDecimal quantity,String reason){

        validateQuantity(quantity);

        return out(actor,new Out(operation,product,batch,Purpose.DISPOSAL,quantity,reason)).getFirst();

    }



    @Transactional(isolation=Isolation.READ_COMMITTED)
    public InventoryMovement restockSale(long actor,UUID operation,long productId,long batchId,BigDecimal quantity,String reason){
        begin(actor,productId);validateQuantity(quantity);
        ProductBatch batch=repository.lockBalance(productId,batchId);usable(batch);
        return entry(actor,new Entry(operation,productId,batchId,null,quantity,reason)).getFirst();
    }

    private Product begin(long actor,long product){

        repository.lockActor(actor);repository.lockProduct(product);return repository.product(product,today());

    }

    private List<Allocation> allocate(Product product,BigDecimal quantity){

        validateQuantity(quantity);

        if(!product.active())throw conflict("El producto está inactivo.");

        var allocations=new ArrayList<Allocation>();

        BigDecimal remaining=quantity;

        for(ProductBatch batch:repository.batches(Long.parseLong(product.id()))){

            if(batch.quantity().signum()<=0||expired(batch))continue;

            BigDecimal take=batch.quantity().min(remaining);

            allocations.add(new Allocation(batch.id(),batch.code(),batch.expiresAt(),take));

            remaining=remaining.subtract(take);

            if(remaining.signum()==0)break;

        }

        if(remaining.signum()>0)throw conflict("No hay existencias utilizables suficientes para la salida.");

        return allocations;

    }

    private void usable(ProductBatch batch){if(expired(batch))throw conflict("El lote está vencido y no puede venderse ni consumirse.");}

    private boolean expired(ProductBatch batch){return batch.expiresAt()!=null&&batch.expiresAt().isBefore(today());}

    private void move(UUID operation,long actor,Product product,ProductBatch batch,String type,BigDecimal delta,String reason,Supplier supplier,Long application){

        BigDecimal after=batch.quantity().add(delta);

        if(after.signum()<0)throw conflict("La salida dejaría existencias negativas.");

        if(after.compareTo(MAX)>0)throw new InventoryException(422,"La cantidad supera la capacidad del saldo del lote.");

        repository.balance(Long.parseLong(batch.id()),after);

        repository.movement(operation,actor,product,batch,type,delta,after,reason,supplier,application);

    }

    private boolean replayed(UUID operation,long actor,String hash){

        var previous=repository.operation(operation);

        if(previous.isEmpty())return false;

        if(previous.get().actor()!=actor||!previous.get().hash().equals(hash))

            throw conflict("El identificador de operación ya se utilizó con otros datos.");

        return true;

    }

    private void operation(UUID operation,long actor,String type,String hash){

        try{repository.operation(operation,actor,type,hash);}

        catch(DataIntegrityViolationException ex){throw conflict("El identificador de operación ya está en uso. Reintenta con los mismos datos.");}

    }

    private record Fingerprint(String type,long product,Long batch,String quantity,Long supplier,Long version,Long application,String reason){}

    private String fingerprint(String type,long product,Long batch,BigDecimal quantity,Long supplier,Long version,Long application,String reason){

        String text=(com.vetmanager.branches.BranchScope.id()==1?"":com.vetmanager.branches.BranchScope.id()+":")+repository.encode(new Fingerprint(type,product,batch,quantity.stripTrailingZeros().toPlainString(),supplier,version,application,reason.strip()));

        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));}

        catch(NoSuchAlgorithmException ex){throw new IllegalStateException("No se pudo identificar la operación.",ex);}

    }

    private static void validateQuantity(BigDecimal quantity){

        if(!com.vetmanager.common.validation.DecimalRules.quantity(quantity,true))throw new InventoryException(422,"Usa una cantidad positiva de hasta seis decimales.");

    }

    private LocalDate today(){return LocalDate.now(zone);}

    private static InventoryException conflict(String message){return new InventoryException(409,message);}

}

