package com.vetmanager.security;

import java.util.*;
import com.fasterxml.jackson.databind.*;
import com.vetmanager.testing.IsolatedDatabase;
import com.vetmanager.users.persistence.*;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.*;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"vet.security.session-per-minute=5"})
@AutoConfigureMockMvc @ActiveProfiles("mysql") @Testcontainers
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
class SecurityHardeningIT {
 @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.4").withDatabaseName("security_audit_it").withUsername("security_it").withPassword(UUID.randomUUID().toString());
 @DynamicPropertySource static void properties(DynamicPropertyRegistry r){IsolatedDatabase.configure(r,MYSQL);String key=Base64.getEncoder().encodeToString(new java.security.SecureRandom().generateSeed(32));r.add("VET_JWT_KEY",()->key);r.add("vet.auth.allowed-origins",()->"https://vet.example.invalid");}
 @Autowired @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping") org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping mappings;
 @Autowired MockMvc mvc;@Autowired JdbcTemplate db;@Autowired ObjectMapper json;@Autowired UserAccountRepository accounts;@Autowired PasswordEncoder passwords;
 record Login(String token,String id,Cookie csrf,String csrfToken,Cookie refresh){}
 private Login login(String ip,String role)throws Exception{
  String name="audit-"+UUID.randomUUID(),pass=UUID.randomUUID()+"a!9";
  var account=accounts.saveAndFlush(new UserAccount(name,"Personal sintético",passwords.encode(pass)));
  db.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo=?",account.getId(),role);
  var csrf=mvc.perform(get("/api/v1/auth/csrf").with(r->{r.setRemoteAddr(ip);return r;})).andExpect(status().isOk()).andReturn();
  var cookie=cookie(csrf,"vet_csrf");String value=json.readTree(csrf.getResponse().getContentAsString()).path("token").asText();
  var grant=mvc.perform(post("/api/v1/auth/login").with(r->{r.setRemoteAddr(ip);return r;}).cookie(cookie).header("X-XSRF-TOKEN",value).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("login",name,"password",pass)))).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andReturn();
  assertThat(grant.getResponse().getHeaders("Set-Cookie").toString()).contains("Secure","HttpOnly","SameSite=Strict");
  return new Login(json.readTree(grant.getResponse().getContentAsString()).path("accessToken").asText(),account.getId().toString(),cookie,value,cookie(grant,"vet_refresh"));
 }
 private Cookie cookie(MvcResult r,String name){String header=r.getResponse().getHeaders("Set-Cookie").stream().filter(v->v.startsWith(name+"=")).findFirst().orElseThrow();return new Cookie(name,header.substring(name.length()+1).split(";",2)[0]);}
 @Test void deniedAccessIsAuditedWithoutArbitraryUrlOrForgedIp()throws Exception{
  mvc.perform(get("/api/v1/medical-records/41").queryParam("secret","never-store-query").header("Authorization","Bearer never-store-token").header("X-Forwarded-For","1.2.3.4").with(r->{r.setRemoteAddr("192.0.2.10");return r;})).andExpect(status().isUnauthorized()).andExpect(header().string("Cache-Control","no-store")).andExpect(header().string("X-Content-Type-Options","nosniff")).andExpect(header().string("X-Frame-Options","DENY"));
  var event=db.queryForMap("SELECT * FROM seguridad_evento WHERE ip='192.0.2.10' ORDER BY id DESC LIMIT 1");
  assertThat(event.get("modulo")).isEqualTo("medical-records");assertThat(((Number)event.get("registro_id")).longValue()).isEqualTo(41);assertThat(event.get("resultado")).isEqualTo("RECHAZADO");assertThat(event.toString()).doesNotContain("never-store","1.2.3.4");assertThat(event.get("trace_id")).isNotNull();
 }
 @Test void actorIsRecordedAndAuditRequiresItsOwnPermission()throws Exception{
  var user=login("192.0.2.20","RECEPTIONIST");
  mvc.perform(get("/api/v1/security-audit").header("Authorization","Bearer "+user.token()).with(r->{r.setRemoteAddr("192.0.2.20");return r;})).andExpect(status().isForbidden());
  assertThat(db.queryForObject("SELECT actor_id FROM seguridad_evento WHERE modulo='auth' AND ip='192.0.2.20' ORDER BY id DESC LIMIT 1",Long.class)).isEqualTo(Long.valueOf(user.id()));
  var admin=login("192.0.2.21","ADMIN");
  mvc.perform(get("/api/v1/security-audit").header("Authorization","Bearer "+admin.token())).andExpect(status().isOk()).andExpect(jsonPath("$[0].result").exists());
  mvc.perform(get("/api/v1/security-audit").param("before","-1").header("Authorization","Bearer "+admin.token())).andExpect(status().is4xxClientError());
 }
 @Test void csrfFailureAndLogoutAreDurableSecurityEvents()throws Exception{
  var user=login("192.0.2.30","RECEPTIONIST");
  mvc.perform(post("/api/v1/auth/refresh").cookie(user.refresh()).with(r->{r.setRemoteAddr("192.0.2.30");return r;})).andExpect(status().isForbidden());
  assertThat(db.queryForObject("SELECT http_status FROM seguridad_evento WHERE ip='192.0.2.30' ORDER BY id DESC LIMIT 1",Integer.class)).isEqualTo(403);
  mvc.perform(post("/api/v1/auth/logout").cookie(user.refresh(),user.csrf()).header("X-XSRF-TOKEN",user.csrfToken()).with(r->{r.setRemoteAddr("192.0.2.30");return r;})).andExpect(status().isNoContent());
  assertThat(db.queryForObject("SELECT actor_id FROM seguridad_evento WHERE ip='192.0.2.30' ORDER BY id DESC LIMIT 1",Long.class)).isEqualTo(Long.valueOf(user.id()));
  mvc.perform(get("/api/v1/auth/me").header("Authorization","Bearer "+user.token())).andExpect(status().isUnauthorized());
 }
 @Test void limitsSessionBootstrapBeforeAuthenticationAndIgnoresForwardedSpoofing()throws Exception{
  for(int i=0;i<5;i++)mvc.perform(get("/api/v1/auth/csrf").header("X-Forwarded-For","203.0.113."+i).with(r->{r.setRemoteAddr("192.0.2.40");return r;})).andExpect(status().isOk());
  mvc.perform(get("/api/v1/auth/csrf").header("X-Forwarded-For","203.0.113.99").with(r->{r.setRemoteAddr("192.0.2.40");return r;})).andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After","60"));
 }
 @Test void injectedLoginNeverCreatesASessionOrLeaksSql()throws Exception{
  String ip="192.0.2.50";var csrf=mvc.perform(get("/api/v1/auth/csrf").with(r->{r.setRemoteAddr(ip);return r;})).andReturn();
  String token=json.readTree(csrf.getResponse().getContentAsString()).path("token").asText();long before=db.queryForObject("SELECT COUNT(*) FROM sesion",Long.class);
  var result=mvc.perform(post("/api/v1/auth/login").cookie(cookie(csrf,"vet_csrf")).header("X-XSRF-TOKEN",token).with(r->{r.setRemoteAddr(ip);return r;}).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("login","' OR 1=1 --","password","synthetic-password")))).andExpect(status().isUnauthorized()).andReturn();
  assertThat(result.getResponse().getContentAsString()).doesNotContain("SELECT","password_hash","synthetic-password");assertThat(db.queryForObject("SELECT COUNT(*) FROM sesion",Long.class)).isEqualTo(before);
 }
 @Test void databaseConstraintErrorsDoNotLogPersonalIdentifiers(org.springframework.boot.test.system.CapturedOutput output){
  String marker="NEVER_LOG_LOGIN_"+UUID.randomUUID();String hash=passwords.encode(UUID.randomUUID().toString());
  accounts.saveAndFlush(new UserAccount(marker,"Cuenta sintética",hash));
  assertThatThrownBy(()->accounts.saveAndFlush(new UserAccount(marker,"Duplicada",hash))).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
  assertThat(output.getAll()).doesNotContain(marker,hash);
 }

 @Test void deeplyNestedJsonIsRejectedBeforeCredentialProcessing()throws Exception{
  String ip="192.0.2.60";var csrf=mvc.perform(get("/api/v1/auth/csrf").with(r->{r.setRemoteAddr(ip);return r;})).andReturn();
  String token=json.readTree(csrf.getResponse().getContentAsString()).path("token").asText();
  String body="{\"login\":\"synthetic\",\"password\":\"synthetic-password\",\"ignored\":"+"[".repeat(101)+"0"+"]".repeat(101)+"}";
  mvc.perform(post("/api/v1/auth/login").cookie(cookie(csrf,"vet_csrf")).header("X-XSRF-TOKEN",token).with(r->{r.setRemoteAddr(ip);return r;}).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
 }

 @Test void everyNonPublicApiMappingRejectsUnauthenticatedAccess()throws Exception{
  int checked=0;
  for(var entry:mappings.getHandlerMethods().entrySet()){
   if(!entry.getValue().getBeanType().getPackageName().startsWith("com.vetmanager"))continue;
   for(String pattern:entry.getKey().getPatternValues()){
    if(!pattern.startsWith("/api/v1/")||pattern.equals("/api/v1/health")||pattern.equals("/api/v1/health/readiness")||pattern.equals("/api/v1/auth/csrf"))continue;
    String path=pattern.replaceAll("\\{[^}]+\\}","42");
    for(var method:entry.getKey().getMethodsCondition().getMethods()){
     var response=mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request(HttpMethod.valueOf(method.name()),path).with(r->{r.setRemoteAddr("192.0.2.70");return r;}).contentType(MediaType.APPLICATION_JSON)).andReturn().getResponse();
     assertThat(response.getStatus()).as("Unauthenticated method %s %s",method,path).isIn(401,403);checked++;
    }
   }
  }
  assertThat(checked).isGreaterThan(100);System.out.println("SECURITY_ENDPOINT_MATRIX protectedMappings="+checked);
 }

}
