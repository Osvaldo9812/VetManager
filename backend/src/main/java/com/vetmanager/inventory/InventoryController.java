package com.vetmanager.inventory;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import com.vetmanager.common.web.ApiProblems;
import com.vetmanager.inventory.InventoryDtos.*;
import com.vetmanager.security.AuthService.Identity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("mysql")
@RequestMapping("/api/v1/inventory")
class InventoryController{
    private final InventoryService service;
    private final InventoryStock stock;
    InventoryController(InventoryService service,InventoryStock stock){this.service=service;this.stock=stock;}
    @GetMapping("/context")
    ResponseEntity<Context> context(){return response(service.context());}
    @GetMapping("/products")
    ResponseEntity<List<Product>> products(@RequestParam(defaultValue="")@Size(max=120)String q,
            @RequestParam(defaultValue="ACTIVE")ProductState state,@RequestParam(defaultValue="0")@Min(0)@Max(100000)int page){
        return response(service.products(q,state,page));
    }
    @GetMapping("/products/{id}")
    ResponseEntity<Detail> detail(@PathVariable @Positive long id){return response(service.detail(id));}
    @PostMapping("/products")
    ResponseEntity<Product> create(@AuthenticationPrincipal Identity actor,@Valid @RequestBody ProductInput input){
        Product result=service.save(actor(actor),null,input);
        return ResponseEntity.created(URI.create("/api/v1/inventory/products/"+result.id())).cacheControl(CacheControl.noStore()).body(result);
    }
    @PutMapping("/products/{id}")
    ResponseEntity<Product> update(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody ProductInput input){
        return response(service.save(actor(actor),id,input));
    }
    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    void category(@AuthenticationPrincipal Identity actor,@Valid @RequestBody CategoryInput input){service.category(actor(actor),input);}
    @PostMapping("/presentations")
    @ResponseStatus(HttpStatus.CREATED)
    void presentation(@AuthenticationPrincipal Identity actor,@Valid @RequestBody PresentationInput input){service.presentation(actor(actor),input);}
    @PostMapping("/suppliers")
    ResponseEntity<Supplier> supplier(@AuthenticationPrincipal Identity actor,@Valid @RequestBody SupplierInput input){
        return response(service.supplier(actor(actor),null,input));
    }
    @PutMapping("/suppliers/{id}")
    ResponseEntity<Supplier> updateSupplier(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody SupplierInput input){
        return response(service.supplier(actor(actor),id,input));
    }
    @PostMapping("/batches")
    ResponseEntity<ProductBatch> batch(@AuthenticationPrincipal Identity actor,@Valid @RequestBody BatchInput input){
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(service.batch(actor(actor),input));
    }
    @PostMapping("/entries")
    ResponseEntity<List<InventoryMovement>> entry(@AuthenticationPrincipal Identity actor,@Valid @RequestBody Entry input){return response(stock.entry(actor(actor),input));}
    @PostMapping("/out")
    ResponseEntity<List<InventoryMovement>> out(@AuthenticationPrincipal Identity actor,@Valid @RequestBody Out input){return response(stock.out(actor(actor),input));}
    @PostMapping("/adjustments")
    ResponseEntity<List<InventoryMovement>> adjust(@AuthenticationPrincipal Identity actor,@Valid @RequestBody StockAdjustment input){return response(stock.adjust(actor(actor),input));}
    @GetMapping("/products/{id}/fefo")
    ResponseEntity<List<Allocation>> fefo(@PathVariable @Positive long id,
            @RequestParam @DecimalMin("0.000001") @Digits(integer=12,fraction=6)BigDecimal quantity){return response(stock.suggest(id,quantity));}
    @GetMapping("/movements")
    ResponseEntity<List<InventoryMovement>> movements(@RequestParam(required=false)@Positive Long productId,
            @RequestParam(required=false)@Positive Long batchId,@RequestParam(defaultValue="0")@Min(0)@Max(100000)int page){
        return response(service.movements(productId,batchId,page));
    }
    @GetMapping("/alerts")
    ResponseEntity<List<StockAlert>> alerts(@RequestParam(defaultValue="30")@Min(0)@Max(365)int days){return response(service.alerts(days));}
    @GetMapping(value="/reports/stock.csv",produces="text/csv")
    ResponseEntity<byte[]> export(@RequestParam(defaultValue="")@Size(max=120)String q,@RequestParam(defaultValue="ALL")ProductState state){
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"inventario.csv\"")
                .header("X-Content-Type-Options","nosniff").body(service.export(q,state));
    }
    @ExceptionHandler(InventoryException.class)
    ResponseEntity<ProblemDetail> error(InventoryException error,HttpServletRequest request){
        var status=HttpStatus.valueOf(error.status);
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(ApiProblems.create(status,"INVENTARIO_"+error.status,error.getMessage(),request));
    }
    private static long actor(Identity actor){return Long.parseLong(actor.id());}
    private static <T>ResponseEntity<T> response(T body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
}
