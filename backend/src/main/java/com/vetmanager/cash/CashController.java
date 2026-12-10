package com.vetmanager.cash;
import java.util.*;import com.vetmanager.cash.CashDtos.*;import com.vetmanager.sales.PosError;import com.vetmanager.inventory.InventoryException;
import com.vetmanager.common.web.ApiProblems;import com.vetmanager.security.AuthService.Identity;
import jakarta.servlet.http.HttpServletRequest;import jakarta.validation.Valid;import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;import org.springframework.http.*;import org.springframework.security.core.annotation.AuthenticationPrincipal;import org.springframework.web.bind.annotation.*;
@RestController @Profile("mysql") @RequestMapping("/api/v1/cash")
class CashController{
 private final CashService service;CashController(CashService service){this.service=service;}
 @GetMapping("/context") ResponseEntity<Context> context(@AuthenticationPrincipal Identity actor){return ok(service.context(id(actor)));}
 @GetMapping("/sessions") ResponseEntity<List<CashSession>> sessions(@AuthenticationPrincipal Identity actor,@RequestParam(defaultValue="0")@Min(0)@Max(100000)int page){return ok(service.sessions(id(actor),actor.permissions().contains("CASH_ADMIN"),page));}
 @GetMapping("/sessions/{id}") ResponseEntity<Cut> get(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id){return ok(service.cut(id(actor),id,actor.permissions().contains("CASH_ADMIN")));}
 @PostMapping("/sessions") ResponseEntity<Cut> open(@AuthenticationPrincipal Identity actor,@Valid @RequestBody Open input){return ok(service.open(id(actor),input));}
 @PostMapping("/sessions/{id}/close") ResponseEntity<Cut> close(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Close input){return ok(service.close(id(actor),id,input));}
 @PostMapping("/sessions/{id}/movements") ResponseEntity<Cut> manual(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Manual input){return ok(service.manual(id(actor),id,input));}
 @PostMapping("/registers") ResponseEntity<CashRegister> register(@AuthenticationPrincipal Identity actor,@Valid @RequestBody RegisterInput input){return ok(service.register(id(actor),null,input));}
 @PutMapping("/registers/{id}") ResponseEntity<CashRegister> register(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody RegisterInput input){return ok(service.register(id(actor),id,input));}
 @PutMapping("/methods/{id}") ResponseEntity<PaymentMethod> method(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody MethodInput input){return ok(service.method(id(actor),id,input));}
 @ExceptionHandler(PosError.class) ResponseEntity<ProblemDetail> error(PosError error,HttpServletRequest request){return problem(error.status,error.getMessage(),request);}
 @ExceptionHandler(InventoryException.class) ResponseEntity<ProblemDetail> error(InventoryException error,HttpServletRequest request){return problem(error.status,error.getMessage(),request);}
 private ResponseEntity<ProblemDetail> problem(int code,String message,HttpServletRequest request){var status=HttpStatus.valueOf(code);return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(ApiProblems.create(status,"CAJA_"+code,message,request));}
 private static long id(Identity actor){return Long.parseLong(actor.id());}
 private static <T>ResponseEntity<T> ok(T body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
}
