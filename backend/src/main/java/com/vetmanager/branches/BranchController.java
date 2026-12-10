package com.vetmanager.branches;
import java.util.*;import com.vetmanager.branches.BranchService.*;import com.vetmanager.security.AuthService.Identity;import com.vetmanager.common.web.ApiProblems;
import jakarta.validation.Valid;import jakarta.validation.constraints.*;import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.*;import org.springframework.http.*;import org.springframework.security.core.annotation.AuthenticationPrincipal;import org.springframework.web.bind.annotation.*;import org.springframework.boot.web.servlet.FilterRegistrationBean;
@RestController @Profile("mysql") @RequestMapping("/api/v1/branches")
class BranchController{
 private final BranchService service;BranchController(BranchService service){this.service=service;}
 @Bean FilterRegistrationBean<BranchFilter> disableServletRegistration(BranchFilter filter){var bean=new FilterRegistrationBean<>(filter);bean.setEnabled(false);return bean;}
 @GetMapping("/context") ResponseEntity<Context> context(@AuthenticationPrincipal Identity actor){var allowed=service.allowed(actor);return ok(new Context(allowed,allowed.isEmpty()?null:allowed.getFirst().id()));}
 @GetMapping ResponseEntity<List<Branch>> all(){return ok(service.all());}
 @PostMapping ResponseEntity<Branch> create(@AuthenticationPrincipal Identity actor,@Valid @RequestBody Input input){return ok(service.save(Long.parseLong(actor.id()),null,input));}
 @PutMapping("/{id}") ResponseEntity<Branch> save(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Input input){return ok(service.save(Long.parseLong(actor.id()),id,input));}
 @GetMapping("/{id}/users") ResponseEntity<List<User>> users(@PathVariable @Positive long id){return ok(service.users(id));}
 @PutMapping("/{id}/users/{user}") ResponseEntity<Void> grant(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@PathVariable @Positive long user,@Valid @RequestBody Grant input){service.grant(Long.parseLong(actor.id()),id,user,input);return ok(null);}
 @ExceptionHandler(BranchError.class) ResponseEntity<ProblemDetail> error(BranchError e,HttpServletRequest request){var s=HttpStatus.valueOf(e.status);return ResponseEntity.status(s).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(ApiProblems.create(s,"SUCURSAL",e.getMessage(),request));}
 private static <T>ResponseEntity<T> ok(T body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
}
