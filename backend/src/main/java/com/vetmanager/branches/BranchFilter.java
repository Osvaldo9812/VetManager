package com.vetmanager.branches;
import java.io.IOException;import com.fasterxml.jackson.databind.ObjectMapper;import com.vetmanager.security.AuthService.Identity;import com.vetmanager.common.web.ApiProblems;
import jakarta.servlet.*;import jakarta.servlet.http.*;import org.springframework.context.annotation.Profile;import org.springframework.stereotype.Component;import org.springframework.security.core.context.SecurityContextHolder;import org.springframework.web.filter.OncePerRequestFilter;
@Component @Profile("mysql")
public class BranchFilter extends OncePerRequestFilter{
 private final BranchService branches;private final ObjectMapper json;BranchFilter(BranchService branches,ObjectMapper json){this.branches=branches;this.json=json;}
 @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)throws ServletException,IOException{
  try{
   var auth=SecurityContextHolder.getContext().getAuthentication();
   if(auth!=null&&auth.getPrincipal() instanceof Identity actor&&!request.getRequestURI().startsWith("/api/v1/auth/")&&!request.getRequestURI().startsWith("/api/v1/branches")){
    var allowed=request.getMethod().equals("GET")&&request.getRequestURI().startsWith("/api/v1/reports/")?branches.reportAllowed(actor):branches.allowed(actor);String header=request.getHeader("X-Branch-Id");long selected;
    try{selected=header==null?allowed.stream().findFirst().map(b->Long.parseLong(b.id())).orElseThrow(()->new BranchError(403,"No tienes una sucursal activa asignada.")):Long.parseLong(header);}
    catch(NumberFormatException e){throw new BranchError(400,"Sucursal inválida.");}
    if(allowed.stream().noneMatch(b->b.id().equals(Long.toString(selected))))throw new BranchError(403,"No tienes acceso a esa sucursal.");
    BranchScope.set(selected);
   }chain.doFilter(request,response);
  }catch(BranchError e){var status=org.springframework.http.HttpStatus.valueOf(e.status);response.setStatus(e.status);response.setHeader("Cache-Control","no-store");response.setContentType("application/problem+json");json.writeValue(response.getOutputStream(),ApiProblems.create(status,"SUCURSAL",e.getMessage(),request));}
  finally{BranchScope.clear();}
 }
}
