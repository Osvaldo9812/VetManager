package com.vetmanager.sales;
import java.util.*;import com.vetmanager.sales.SaleDtos.*;import com.vetmanager.inventory.InventoryException;
import com.vetmanager.security.AuthService.Identity;import com.vetmanager.common.web.ApiProblems;
import jakarta.servlet.http.HttpServletRequest;import jakarta.validation.Valid;import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;import org.springframework.http.*;import org.springframework.security.core.annotation.AuthenticationPrincipal;import org.springframework.web.bind.annotation.*;
@RestController @Profile("mysql") @RequestMapping("/api/v1/sales")
class SaleController{
 private final SaleService service;SaleController(SaleService service){this.service=service;}
 @GetMapping("/context") ResponseEntity<Context> context(@AuthenticationPrincipal Identity actor,@RequestParam(defaultValue="")@Size(max=120)String q){return ok(service.context(id(actor),q,actor.permissions().contains("SALE_CONFIG")));}
 @GetMapping("/customers") ResponseEntity<List<Customer>> customers(@RequestParam(defaultValue="")@Size(max=120)String q){return ok(service.customers(q));}
 @GetMapping("/customers/{id}/pets") ResponseEntity<List<Patient>> patients(@PathVariable @Positive long id){return ok(service.patients(id));}
 @GetMapping ResponseEntity<List<Sale>> history(@RequestParam(defaultValue="")@Size(max=120)String q,@RequestParam(defaultValue="")@Pattern(regexp="|PENDING|PAID|REFUNDED|CANCELLED")String state,
  @RequestParam(defaultValue="0")@Min(0)@Max(100000)int page){return ok(service.history(q,state,page));}
 @GetMapping("/{id}") ResponseEntity<Detail> detail(@PathVariable @Positive long id){return ok(service.detail(id));}
 @PostMapping ResponseEntity<Detail> create(@AuthenticationPrincipal Identity actor,@Valid @RequestBody Draft input){return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(service.save(id(actor),null,input,actor.permissions().contains("SALE_DISCOUNT")));}
 @PutMapping("/{id}") ResponseEntity<Detail> save(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Draft input){return ok(service.save(id(actor),id,input,actor.permissions().contains("SALE_DISCOUNT")));}
 @PostMapping("/{id}/checkout") ResponseEntity<Detail> checkout(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Checkout input){return ok(service.checkout(id(actor),id,input,actor.permissions().contains("SALE_DISPENSE")));}
 @PostMapping("/{id}/cancel") ResponseEntity<Detail> cancel(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Change input){return ok(service.cancel(id(actor),id,input));}
 @PostMapping("/{id}/refund") ResponseEntity<Detail> refund(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody RefundInput input){return ok(service.refund(id(actor),id,input));}
 @PutMapping("/products/{id}/price") ResponseEntity<ProductOption> price(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody PriceInput input){return ok(service.price(id(actor),id,input));}
 @PostMapping("/services") ResponseEntity<ServiceOption> createService(@AuthenticationPrincipal Identity actor,@Valid @RequestBody ServiceInput input){return ok(service.service(id(actor),null,input));}
 @PutMapping("/services/{id}") ResponseEntity<ServiceOption> service(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody ServiceInput input){return ok(service.service(id(actor),id,input));}
 @ExceptionHandler(PosError.class) ResponseEntity<ProblemDetail> error(PosError error,HttpServletRequest request){return problem(error.status,error.getMessage(),request);}
 @ExceptionHandler(InventoryException.class) ResponseEntity<ProblemDetail> error(InventoryException error,HttpServletRequest request){return problem(error.status,error.getMessage(),request);}
 private ResponseEntity<ProblemDetail> problem(int code,String message,HttpServletRequest request){var status=HttpStatus.valueOf(code);return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(ApiProblems.create(status,"VENTA_"+code,message,request));}
 private static long id(Identity actor){return Long.parseLong(actor.id());}private static <T>ResponseEntity<T> ok(T body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
}
