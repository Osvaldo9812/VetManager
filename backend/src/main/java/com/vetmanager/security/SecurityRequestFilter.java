package com.vetmanager.security;

import java.io.IOException;
import java.util.Set;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vetmanager.common.web.ApiProblems;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Never captures request bodies, arbitrary paths, query strings, headers or token material. */
class SecurityRequestFilter extends OncePerRequestFilter {
    static final String ACTOR="vet.audit.actor";
    private static final Set<String> MODULES=Set.of("auth","users","roles","permissions","audit","security-audit","owners","pets","appointments","medical","medical-records","consultations","preventive","prescriptions","hospitalizations","surgeries","laboratory","inventory","purchases","sales","cash","billing","branches","reports","notifications");
    private final SecurityAuditStore audit;private final RequestRateLimiter limiter;private final ObjectMapper json;
    SecurityRequestFilter(SecurityAuditStore audit,RequestRateLimiter limiter,ObjectMapper json){this.audit=audit;this.limiter=limiter;this.json=json;}
    @Override protected boolean shouldNotFilter(HttpServletRequest request){return !request.getRequestURI().startsWith("/api/v1/")||(request.getRequestURI().equals("/api/v1/health")||request.getRequestURI().equals("/api/v1/health/readiness"))||request.getMethod().equals("OPTIONS");}
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)throws ServletException,IOException{
        // Enforce no-store on clinical and administrative API data, including errors and attachments.
        response.setHeader("Cache-Control","no-store");boolean unexpected=false;
        try{
            if(!limiter.allow(request.getRemoteAddr(),request.getRequestURI().startsWith("/api/v1/auth/"))){
                response.setStatus(429);response.setHeader("Retry-After","60");response.setContentType("application/problem+json");
                json.writeValue(response.getOutputStream(),ApiProblems.create(HttpStatus.TOO_MANY_REQUESTS,"LIMITE_SOLICITUDES","Espera antes de volver a intentar.",request));
            }else chain.doFilter(request,response);
        }catch(IOException|ServletException|RuntimeException e){unexpected=true;throw e;}
        finally{
            // The CSRF bootstrap is not itself an access to a patient/operation.
            if(!request.getRequestURI().equals("/api/v1/auth/csrf")){
                var auth=SecurityContextHolder.getContext().getAuthentication();Long actor=null;
                if(auth!=null&&auth.getPrincipal() instanceof AuthService.Identity user)actor=Long.valueOf(user.id());
                if(actor==null&&request.getAttribute(ACTOR) instanceof Long id)actor=id;
                String[] parts=request.getRequestURI().substring("/api/v1/".length()).split("/");
                String module=parts.length>0&&MODULES.contains(parts[0])?parts[0]:"other";Long resource=null;
                if(!module.equals("other"))for(int i=1;i<parts.length;i++)if(parts[i].matches("[1-9][0-9]{0,18}")){try{resource=Long.valueOf(parts[i]);}catch(NumberFormatException ignored){}break;}
                String ip=request.getRemoteAddr();if(ip==null||!ip.matches("[0-9a-fA-F:.%]{1,64}"))ip=null;
                String method=Set.of("GET","POST","PUT","DELETE","PATCH","HEAD").contains(request.getMethod())?request.getMethod():"OTHER";
                try{audit.append(actor,method,module,resource,unexpected?500:response.getStatus(),ip,(String)request.getAttribute("traceId"));}
                catch(RuntimeException e){LoggerFactory.getLogger(SecurityRequestFilter.class).error("SECURITY_AUDIT_WRITE_FAILED exceptionType={}",e.getClass().getSimpleName());}
            }
        }
    }
}
