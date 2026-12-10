package com.vetmanager.security;

import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.http.CacheControl;

@RestController
@Profile("mysql")
class SecurityAuditController {
    private final JdbcClient db;
    SecurityAuditController(JdbcClient db){this.db=db;}
    @GetMapping("/api/v1/security-audit")
    ResponseEntity<List<Event>> list(@RequestParam(defaultValue="0") @jakarta.validation.constraints.Min(0) long before) {
        var events=db.sql("""
            SELECT id,creado_en,actor_id,accion,modulo,registro_id,resultado,http_status,ip,trace_id
            FROM seguridad_evento WHERE (:before=0 OR id<:before) ORDER BY id DESC LIMIT 100
            """).param("before",before).query((rs,n)->new Event(rs.getString("id"),rs.getString("creado_en"),rs.getString("actor_id"),rs.getString("accion"),rs.getString("modulo"),rs.getString("registro_id"),rs.getString("resultado"),rs.getInt("http_status"),rs.getString("ip"),rs.getString("trace_id"))).list();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(events);
    }
    record Event(String id,String occurredAt,String userId,String action,String module,String recordId,String result,int status,String ip,String traceId){}
}
