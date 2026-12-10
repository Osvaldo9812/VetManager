package com.vetmanager.billing;
import java.util.*;import com.fasterxml.jackson.databind.JsonNode;import com.vetmanager.billing.BillingDtos.*;
import com.vetmanager.common.web.ApiProblems;import com.vetmanager.security.AuthService.Identity;import com.vetmanager.sales.PosError;
import jakarta.servlet.http.HttpServletRequest;import jakarta.validation.Valid;import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;import org.springframework.http.*;import org.springframework.security.core.annotation.AuthenticationPrincipal;import org.springframework.web.bind.annotation.*;
@RestController @Profile("mysql") @RequestMapping("/api/v1/billing")
class BillingController{
 private final BillingService service;BillingController(BillingService service){this.service=service;}
 @GetMapping("/owners") ResponseEntity<List<com.vetmanager.sales.FiscalSaleReader.OwnerChoice>> owners(@RequestParam(defaultValue="")@Size(max=120)String q){return ok(service.owners(q));}
 @GetMapping("/sales") ResponseEntity<List<com.vetmanager.sales.Sale>> sales(@RequestParam(defaultValue="")@Size(max=120)String q,@RequestParam(defaultValue="0")@Min(0)@Max(100000)int page){return ok(service.sales(q,page));}
 @GetMapping("/sales/{id}") ResponseEntity<com.vetmanager.sales.FiscalSaleReader.Snapshot> sale(@PathVariable @Positive long id){return ok(service.sale(id));}
 @GetMapping("/context") ResponseEntity<Context> context(){return ok(service.context());}
 @GetMapping("/catalogs/{name}") ResponseEntity<List<JsonNode>> catalog(@PathVariable String name,@RequestParam(defaultValue="")@Size(max=120)String q){return ok(service.catalog(name,q));}
 @GetMapping("/clients") ResponseEntity<List<Client>> clients(@RequestParam(defaultValue="")@Size(max=120)String q,@RequestParam(defaultValue="0")@Min(0)@Max(100000)int page){return ok(service.clients(q,page));}
 @PostMapping("/clients") ResponseEntity<Client> createClient(@AuthenticationPrincipal Identity actor,@Valid @RequestBody ProfileInput input){return ok(service.client(actor(actor),null,input));}
 @PutMapping("/clients/{id}") ResponseEntity<Client> client(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody ProfileInput input){return ok(service.client(actor(actor),id,input));}
 @PutMapping("/issuer") ResponseEntity<Issuer> issuer(@AuthenticationPrincipal Identity actor,@Valid @RequestBody IssuerInput input){return ok(service.issuer(actor(actor),input));}
 @GetMapping("/invoices") ResponseEntity<List<Invoice>> invoices(@RequestParam(defaultValue="")@Pattern(regexp="|DRAFT|QUEUED|PROCESSING|TEST_VALIDATED|TEST_CANCELLED|STAMPED|CANCEL_PENDING|CANCELLED|UNKNOWN|REJECTED|VOID")String state,@RequestParam(defaultValue="0")@Min(0)@Max(100000)int page){return ok(service.invoices(state,page));}
 @GetMapping("/invoices/{id}") ResponseEntity<Detail> get(@PathVariable @Positive long id){return ok(service.detail(id));}
 @PostMapping("/invoices") ResponseEntity<Detail> create(@AuthenticationPrincipal Identity actor,@Valid @RequestBody Draft input){return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(service.create(actor(actor),input));}
 @PostMapping("/invoices/{id}/stamp") ResponseEntity<Detail> stamp(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Command input){return accepted(service.command(actor(actor),id,input,"STAMP"));}
 @PostMapping("/invoices/{id}/status") ResponseEntity<Detail> status(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Command input){return accepted(service.command(actor(actor),id,input,"STATUS"));}
 @PostMapping("/invoices/{id}/cancel") ResponseEntity<Detail> cancel(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Cancellation input){return accepted(service.cancel(actor(actor),id,input));}
 @PostMapping("/invoices/{id}/void") ResponseEntity<Detail> discard(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Command input){return ok(service.discard(actor(actor),id,input));}
 @GetMapping("/invoices/{id}/documents/{document}") ResponseEntity<byte[]> document(@PathVariable @Positive long id,@PathVariable @Positive long document){
  var file=service.document(id,document);String extension=file.type().equals("PDF")?"pdf":file.type().equals("XML")?"xml":"txt";
  String mime=file.type().equals("PDF")?"application/pdf":file.type().equals("XML")?"application/xml":"text/plain;charset=UTF-8";
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("X-Content-Type-Options","nosniff").header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+(file.test()?"PRUEBA-SIN-VALIDEZ-FISCAL-":"CFDI-")+id+"-"+document+"."+extension+"\"").contentType(MediaType.parseMediaType(mime)).body(file.bytes());
 }
 @ExceptionHandler(BillingError.class) ResponseEntity<ProblemDetail> error(BillingError e,HttpServletRequest request){return problem(e.status,e.code,e.getMessage(),request);}
 @ExceptionHandler(PosError.class) ResponseEntity<ProblemDetail> error(PosError e,HttpServletRequest request){return problem(e.status,"FISCAL_SALE",e.getMessage(),request);}
 @ExceptionHandler(com.vetmanager.inventory.InventoryException.class) ResponseEntity<ProblemDetail> error(com.vetmanager.inventory.InventoryException e,HttpServletRequest request){return problem(e.status,"FISCAL_ACTOR",e.getMessage(),request);}
 private ResponseEntity<ProblemDetail> problem(int status,String code,String message,HttpServletRequest request){var s=HttpStatus.valueOf(status);return ResponseEntity.status(s).cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(ApiProblems.create(s,code,message,request));}
 private static long actor(Identity i){return Long.parseLong(i.id());}private static <T>ResponseEntity<T> ok(T body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
 private static <T>ResponseEntity<T> accepted(T body){return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).body(body);}
}
