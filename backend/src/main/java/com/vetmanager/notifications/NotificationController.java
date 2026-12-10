package com.vetmanager.notifications;
import java.util.*;import static com.vetmanager.notifications.NotificationModels.*;
import com.vetmanager.security.AuthService.Identity;import com.vetmanager.common.web.ApiProblems;
import jakarta.validation.Valid;import jakarta.validation.constraints.*;import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;import org.springframework.http.*;import org.springframework.security.core.annotation.AuthenticationPrincipal;import org.springframework.web.bind.annotation.*;

@RestController @Profile("mysql") @RequestMapping("/api/v1/notifications")
class NotificationController {
 private final NotificationService service;private final NotificationWorker worker;
 NotificationController(NotificationService service,NotificationWorker worker){this.service=service;this.worker=worker;}
 @GetMapping("/context") ResponseEntity<?> context(@AuthenticationPrincipal Identity actor){return ok(service.context(actor.permissions().contains("NOTIFICATIONS_CONFIG"),worker.externalEnabled(),worker.readiness()));}
 @GetMapping("/unread-count") ResponseEntity<?> unread(@AuthenticationPrincipal Identity actor){return ok(Map.of("count",service.unread(Long.parseLong(actor.id()))));}
 @GetMapping("/inbox") ResponseEntity<?> inbox(@AuthenticationPrincipal Identity actor,@RequestParam(defaultValue="0")int page){return ok(service.notices(Long.parseLong(actor.id()),false,page,""));}
 @PostMapping("/{id}/read") ResponseEntity<?> read(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id){service.read(Long.parseLong(actor.id()),id);return ok(Map.of());}
 @GetMapping("/history") ResponseEntity<?> history(@AuthenticationPrincipal Identity actor,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="")String state){return ok(service.notices(Long.parseLong(actor.id()),true,page,state));}
 @GetMapping("/{id}/attempts") ResponseEntity<?> attempts(@PathVariable @Positive long id){return ok(service.attempts(id));}
 @PostMapping("/{id}/retry") ResponseEntity<?> retry(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Action input){service.action(Long.parseLong(actor.id()),id,input,true);return ok(Map.of());}
 @PostMapping("/{id}/cancel") ResponseEntity<?> cancel(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id,@Valid @RequestBody Action input){service.action(Long.parseLong(actor.id()),id,input,false);return ok(Map.of());}
 @PutMapping("/rules/{type}/{channel}") ResponseEntity<?> rule(@AuthenticationPrincipal Identity actor,@PathVariable Kind type,@PathVariable Channel channel,@Valid @RequestBody RuleInput input){service.rule(Long.parseLong(actor.id()),type,channel,input);return ok(Map.of());}
 @PutMapping("/email-authorization") ResponseEntity<?> authorize(@AuthenticationPrincipal Identity actor,@Valid @RequestBody Authorization input){service.authorize(Long.parseLong(actor.id()),input);return ok(Map.of());}
 @GetMapping("/preferences") ResponseEntity<?> preferences(@AuthenticationPrincipal Identity actor){return ok(service.preferences(Long.parseLong(actor.id()),null));}
 @PutMapping("/preferences/{type}/{channel}") ResponseEntity<?> preference(@AuthenticationPrincipal Identity actor,@PathVariable Kind type,@PathVariable Channel channel,@Valid @RequestBody PreferenceInput input){service.preference(Long.parseLong(actor.id()),null,type,channel,input);return ok(Map.of());}
 @GetMapping("/owners/{owner}/preferences") ResponseEntity<?> ownerPreferences(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long owner){return ok(service.preferences(Long.parseLong(actor.id()),owner));}
 @PutMapping("/owners/{owner}/preferences/{type}/{channel}") ResponseEntity<?> ownerPreference(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long owner,@PathVariable Kind type,@PathVariable Channel channel,@Valid @RequestBody PreferenceInput input){service.preference(Long.parseLong(actor.id()),owner,type,channel,input);return ok(Map.of());}
 @PostMapping("/run") ResponseEntity<?> run(@AuthenticationPrincipal Identity actor){service.requestCycle(Long.parseLong(actor.id()));worker.runAsync();return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).body(Map.of("state","SCHEDULED"));}
 @GetMapping("/follow-ups") ResponseEntity<?> followUps(@AuthenticationPrincipal Identity actor){return ok(service.followUps(actor));}
 @PostMapping("/follow-ups") ResponseEntity<?> followUp(@AuthenticationPrincipal Identity actor,@Valid @RequestBody FollowUp input){return ok(Map.of("id",Long.toString(service.followUp(actor,input))));}
 @PostMapping("/follow-ups/{id}/complete") ResponseEntity<?> complete(@AuthenticationPrincipal Identity actor,@PathVariable @Positive long id){service.complete(actor,id);return ok(Map.of());}
 @ExceptionHandler(NotificationError.class) ResponseEntity<ProblemDetail> error(NotificationError e,HttpServletRequest request){var status=HttpStatus.valueOf(e.status);return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(ApiProblems.create(status,"NOTIFICATION",e.getMessage(),request));}
 @ExceptionHandler(org.springframework.core.task.TaskRejectedException.class) ResponseEntity<ProblemDetail> busy(HttpServletRequest request){return ResponseEntity.status(429).body(ApiProblems.create(HttpStatus.TOO_MANY_REQUESTS,"NOTIFICATION_BUSY","Ya hay un ciclo en curso. Espera antes de solicitar otro.",request));}
 private static ResponseEntity<?> ok(Object body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
}
