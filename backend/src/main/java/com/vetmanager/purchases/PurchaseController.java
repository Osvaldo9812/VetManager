package com.vetmanager.purchases;
import java.util.List;
import com.vetmanager.common.web.ApiProblems;
import com.vetmanager.inventory.*;
import com.vetmanager.purchases.PurchaseDtos.*;
import com.vetmanager.security.AuthService.Identity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
@RestController @Profile("mysql") @RequestMapping("/api/v1/purchases")
class PurchaseController{
 private final PurchaseService service;private final SupplierDirectory suppliers;
 PurchaseController(PurchaseService service,SupplierDirectory suppliers){this.service=service;this.suppliers=suppliers;}
 @GetMapping("/context") ResponseEntity<Context> context(@RequestParam(defaultValue="")@Size(max=120)String q){return ok(service.context(q));}
 @GetMapping("/suppliers") ResponseEntity<List<Supplier>> suppliers(@RequestParam(defaultValue="")@Size(max=120)String q,
  @RequestParam(defaultValue="ALL")@Pattern(regexp="ALL|ACTIVE|INACTIVE")String state,@RequestParam(defaultValue="0")@Min(0)@Max(100000)int page){
  return ok(suppliers.all().stream().filter(s->s.name().toLowerCase(java.util.Locale.ROOT).contains(q.strip().toLowerCase(java.util.Locale.ROOT)))
   .filter(s->state.equals("ALL")||s.active()==state.equals("ACTIVE")).skip(page*20L).limit(21).toList());
 }
 @GetMapping("/suppliers/{id}") ResponseEntity<Supplier> supplier(@PathVariable @Positive long id){return ok(suppliers.get(id));}
 @PostMapping("/suppliers") ResponseEntity<Supplier> createSupplier(@AuthenticationPrincipal Identity actor,@Valid @RequestBody SupplierInput input){
  return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(suppliers.save(actor(actor),null,input));
 }
 @PutMapping("/suppliers/{id}") ResponseEntity<Supplier> updateSupplier(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody SupplierInput input){return ok(suppliers.save(actor(actor),id,input));}
 @DeleteMapping("/suppliers/{id}") ResponseEntity<Supplier> archive(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Archive input){return ok(service.archive(actor(actor),id,input));}
 @GetMapping("/orders") ResponseEntity<List<Order>> orders(@RequestParam(defaultValue="")@Size(max=120)String q,@RequestParam(required=false)State state,
  @RequestParam(required=false)@Positive Long supplierId,@RequestParam(defaultValue="0")@Min(0)@Max(100000)int page){return ok(service.orders(q,state,supplierId,page));}
 @GetMapping("/orders/{id}") ResponseEntity<Detail> get(@PathVariable @Positive long id){return ok(service.detail(id));}
 @PostMapping("/orders") ResponseEntity<Detail> create(@AuthenticationPrincipal Identity actor,@Valid @RequestBody Draft input){
  return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(service.save(actor(actor),null,input));}
 @PutMapping("/orders/{id}") ResponseEntity<Detail> save(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Draft input){return ok(service.save(actor(actor),id,input));}
 @PostMapping("/orders/{id}/submit") ResponseEntity<Detail> submit(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Change input){return ok(service.transition(actor(actor),id,input,true));}
 @PostMapping("/orders/{id}/cancel") ResponseEntity<Detail> cancel(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Change input){return ok(service.transition(actor(actor),id,input,false));}
 @PostMapping("/orders/{id}/receipts") ResponseEntity<Detail> receive(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Receipt input){return ok(service.receive(actor(actor),id,input));}
 @PostMapping("/orders/{id}/returns") ResponseEntity<Detail> returnGoods(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody ReturnInput input){return ok(service.returnGoods(actor(actor),id,input));}
 @ExceptionHandler(PurchaseError.class) ResponseEntity<ProblemDetail> error(PurchaseError error,HttpServletRequest request){return problem(error.status,error.getMessage(),request);}
 @ExceptionHandler(InventoryException.class) ResponseEntity<ProblemDetail> stockError(InventoryException error,HttpServletRequest request){return problem(error.status,error.getMessage(),request);}
 private ResponseEntity<ProblemDetail> problem(int code,String message,HttpServletRequest request){
  var status=HttpStatus.valueOf(code);return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PROBLEM_JSON)
   .body(ApiProblems.create(status,"COMPRA_"+code,message,request));
 }
 private static long actor(Identity actor){return Long.parseLong(actor.id());}
 private static <T>ResponseEntity<T> ok(T body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
}
