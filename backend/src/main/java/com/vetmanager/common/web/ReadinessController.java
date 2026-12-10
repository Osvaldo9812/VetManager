package com.vetmanager.common.web;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
/** Readiness requires the configured application database; no connection detail is returned. */
@RestController @Profile("mysql")
class ReadinessController {
 private final JdbcClient db;
 ReadinessController(JdbcClient db){this.db=db;}
 @GetMapping("/api/v1/health/readiness")
 ResponseEntity<HealthController.HealthResponse> ready(){
  try{db.sql("SELECT 1").query(Integer.class).single();return response(HttpStatus.OK,"UP");}
  catch(RuntimeException ignored){return response(HttpStatus.SERVICE_UNAVAILABLE,"DOWN");}
 }
 private ResponseEntity<HealthController.HealthResponse> response(HttpStatus status,String state){return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(new HealthController.HealthResponse(state));}
}
