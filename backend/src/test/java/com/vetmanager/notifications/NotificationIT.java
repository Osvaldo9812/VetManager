package com.vetmanager.notifications;
import java.security.SecureRandom;import java.time.*;import java.util.*;import java.util.concurrent.*;
import com.fasterxml.jackson.databind.*;import com.vetmanager.users.persistence.*;import com.vetmanager.branches.BranchScope;
import jakarta.servlet.http.Cookie;import org.junit.jupiter.api.*;import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.*;import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.*;import org.springframework.test.web.servlet.*;import org.springframework.transaction.*;import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;import org.testcontainers.junit.jupiter.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;import static org.assertj.core.api.Assertions.*;
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(properties={"vet.notifications.worker-enabled=false","vet.notifications.external-enabled=true","vet.fiscal.worker-enabled=false"})
@AutoConfigureMockMvc(print=org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint.NONE) @ActiveProfiles("mysql") @Testcontainers
class NotificationIT {
 @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.4").withDatabaseName("notification_it").withUsername("notification_it").withPassword(UUID.randomUUID().toString());
 @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        com.vetmanager.testing.IsolatedDatabase.configure(r,MYSQL,true);byte[] key=new SecureRandom().generateSeed(32);r.add("VET_DB_URL",MYSQL::getJdbcUrl);r.add("VET_DB_USER",MYSQL::getUsername);r.add("VET_DB_PASSWORD",MYSQL::getPassword);r.add("VET_JWT_KEY",()->Base64.getEncoder().encodeToString(key));}
 @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired JdbcTemplate db;@Autowired UserAccountRepository accounts;@Autowired PasswordEncoder passwords;
 @Autowired NotificationWorker worker;@Autowired NotificationRepository repo;@Autowired PlatformTransactionManager manager;@Autowired FakeEmail email;
 @org.springframework.boot.test.context.TestConfiguration static class Adapters{@org.springframework.context.annotation.Bean @org.springframework.context.annotation.Primary FakeEmail fake(){return new FakeEmail();}}
 static class FakeEmail implements NotificationEmailSender{int calls;String fault="";public String readiness(){return "CONFIGURED_NOT_TESTED";}public synchronized void send(long id,String recipient,String subject,String body){calls++;if(fault.equals("retry"))throw new Failure("SMTP_CONNECTION_REFUSED",true,false);if(fault.equals("unknown"))throw new Failure("SMTP_RESULT_UNCERTAIN",false,true);}}
 record Staff(long id,long vet,String bearer){} record Fixture(Staff actor,long branch,long owner,long pet,long visit,long appointment){}
 @BeforeEach void reset(){email.calls=0;email.fault="";db.update("UPDATE notificacion_regla SET activa=FALSE");db.update("UPDATE notificacion SET estado='CANCELLED' WHERE estado IN ('QUEUED','RETRY','PROCESSING')");}
 @AfterEach void clear(){BranchScope.clear();}
 @Test void allSevenSourcesAreDeduplicatedAndInboxesArePrivate()throws Exception{
  Fixture f=fixture();for(var type:NotificationModels.Kind.values())rule(f,type.name(),"INTERNAL",true);
  assertThat(worker.generate()).isPositive();int before=db.queryForObject("SELECT COUNT(*) FROM notificacion WHERE sucursal_id=?",Integer.class,f.branch());worker.generate();assertThat(db.queryForObject("SELECT COUNT(*) FROM notificacion WHERE sucursal_id=?",Integer.class,f.branch())).isEqualTo(before);drain(worker);
  assertThat(db.queryForList("SELECT DISTINCT tipo FROM notificacion WHERE sucursal_id=? AND estado='CREATED'",String.class,f.branch())).contains("APPOINTMENT","VACCINE","DEWORMING","FOLLOW_UP","HOSPITALIZATION","LOW_STOCK","EXPIRY");
  long id=job(f,"APPOINTMENT");assertThatThrownBy(()->db.update("UPDATE notificacion SET destinatario='U00000000' WHERE id=?",id)).isInstanceOf(org.springframework.jdbc.UncategorizedSQLException.class);assertThat(db.queryForObject("SELECT destinatario FROM notificacion WHERE id=?",String.class,id)).isEqualTo("U"+f.actor().id());Staff viewer=staff(true);db.update("INSERT INTO usuario_sucursal(usuario_id,sucursal_id,permitido) VALUES (?,?,TRUE)",viewer.id(),f.branch());
  mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/notifications/"+id+"/read").header("Authorization",viewer.bearer()).header("X-Branch-Id",f.branch())).andExpect(status().isNotFound());
  mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/notifications/history").header("Authorization",viewer.bearer()).header("X-Branch-Id",f.branch())).andExpect(status().isForbidden());
  post(f,"/"+id+"/read",Map.of()).andExpect(status().isOk());get(f,"/inbox").andExpect(status().isOk());get(f,"/unread-count").andExpect(status().isOk());
  assertThat(email.calls).isZero();
 }
 @Test void changedAppointmentAndOptOutAreRechecked()throws Exception{
  Fixture f=fixture();rule(f,"APPOINTMENT","INTERNAL",true);worker.generate();db.update("UPDATE cita SET estado='CANCELLED' WHERE id=?",f.appointment());drain(worker);assertThat(state(job(f,"APPOINTMENT"))).isEqualTo("SKIPPED");
  db.update("UPDATE cita SET estado='PENDING',inicio=DATE_ADD(inicio,INTERVAL 5 MINUTE),fin=DATE_ADD(fin,INTERVAL 5 MINUTE) WHERE id=?",f.appointment());worker.generate();
  put(f,"/preferences/APPOINTMENT/INTERNAL",Map.of("enabled",false,"consent","Baja solicitada")).andExpect(status().isOk());drain(worker);
  assertThat(db.queryForObject("SELECT COUNT(*) FROM notificacion WHERE sucursal_id=? AND estado='CREATED'",Integer.class,f.branch())).isZero();
 }
 @Test void externalGatesNeverCallTransportWithoutAuthorization()throws Exception{
  Fixture f=fixture();ownerOptIn(f);rule(f,"APPOINTMENT","EMAIL",true);worker.generate();
  var disabled=new NotificationWorker(repo,email,manager,"America/Mexico_City",false,false);drain(disabled);long id=job(f,"APPOINTMENT");assertThat(state(id)).isEqualTo("BLOCKED");assertThat(email.calls).isZero();
  post(f,"/"+id+"/retry",Map.of("reason","Revisar autorización")).andExpect(status().isOk());drain(worker);assertThat(code(id)).isEqualTo("EMAIL_NOT_AUTHORIZED");assertThat(email.calls).isZero();
  put(f,"/email-authorization",Map.of("authorized",true,"reason","Prueba con adaptador falso","confirmation","NO")).andExpect(status().isUnprocessableEntity());
  authorize(f);post(f,"/"+id+"/retry",Map.of("reason","Adaptador falso autorizado")).andExpect(status().isOk());drain(worker);assertThat(state(id)).isEqualTo("ACCEPTED");assertThat(email.calls).isEqualTo(1);
 }
 @Test void retriesAreBoundedAndUncertainResultsAreNeverResent()throws Exception{
  Fixture f=fixture();ownerOptIn(f);authorize(f);rule(f,"APPOINTMENT","EMAIL",true);worker.generate();long id=job(f,"APPOINTMENT");email.fault="retry";
  drain(worker);assertThat(state(id)).isEqualTo("RETRY");for(int i=0;i<2;i++){post(f,"/"+id+"/retry",Map.of("reason","Reintento controlado")).andExpect(status().isOk());drain(worker);}assertThat(state(id)).isEqualTo("FAILED");assertThat(email.calls).isEqualTo(3);post(f,"/"+id+"/retry",Map.of("reason","No permitido")).andExpect(status().isConflict());
  Fixture second=fixture();ownerOptIn(second);authorize(second);rule(second,"APPOINTMENT","EMAIL",true);worker.generate();long uncertain=job(second,"APPOINTMENT");email.fault="unknown";drain(worker);assertThat(state(uncertain)).isEqualTo("UNKNOWN");int calls=email.calls;drain(worker);assertThat(email.calls).isEqualTo(calls);post(second,"/"+uncertain+"/retry",Map.of("reason","No duplicar")).andExpect(status().isConflict());
 }
 @Test void changedOwnerContactAndWhatsAppAreNotSent()throws Exception{
  Fixture f=fixture();ownerOptIn(f);authorize(f);rule(f,"APPOINTMENT","EMAIL",true);worker.generate();db.update("UPDATE propietario SET correo='changed@example.invalid' WHERE id=?",f.owner());drain(worker);assertThat(code(job(f,"APPOINTMENT"))).isEqualTo("CONTACT_CHANGED");assertThat(email.calls).isZero();
  db.update("UPDATE propietario SET telefono='525500000000' WHERE id=?",f.owner());
  put(f,"/owners/"+f.owner()+"/preferences/APPOINTMENT/WHATSAPP",Map.of("enabled",true,"destination","+525500000000","consent","Número internacional confirmado de prueba")).andExpect(status().isOk());
  put(f,"/preferences/APPOINTMENT/WHATSAPP",Map.of("enabled",true,"destination","+525500000000","consent","Preferencia de prueba")).andExpect(status().isOk());rule(f,"APPOINTMENT","WHATSAPP",true);worker.generate();drain(worker);assertThat(db.queryForObject("SELECT DISTINCT codigo FROM notificacion WHERE sucursal_id=? AND canal='WHATSAPP'",String.class,f.branch())).isEqualTo("WHATSAPP_NOT_IMPLEMENTED");assertThat(email.calls).isZero();
 }
 @Test void expiredExternalLeaseIsUnknownAndConcurrentClaimsDoNotDuplicate()throws Exception{
  Fixture f=fixture();ownerOptIn(f);authorize(f);rule(f,"APPOINTMENT","EMAIL",true);worker.generate();long id=job(f,"APPOINTMENT");
  db.update("UPDATE notificacion SET estado='PROCESSING',intentos=1,bloqueada_en=DATE_SUB(UTC_TIMESTAMP(6),INTERVAL 10 MINUTE),bloqueo=? WHERE id=?",UUID.randomUUID().toString(),id);drain(worker);assertThat(state(id)).isEqualTo("UNKNOWN");assertThat(email.calls).isZero();
  Fixture second=fixture();ownerOptIn(second);authorize(second);rule(second,"APPOINTMENT","EMAIL",true);worker.generate();
  try(var executor=Executors.newFixedThreadPool(2)){var barrier=new CyclicBarrier(2);var a=executor.submit(()->{barrier.await();return worker.processOne();});var b=executor.submit(()->{barrier.await();return worker.processOne();});a.get(20,TimeUnit.SECONDS);b.get(20,TimeUnit.SECONDS);}assertThat(state(job(second,"APPOINTMENT"))).isEqualTo("ACCEPTED");assertThat(email.calls).isEqualTo(1);
 }
 @Test void followUpsRequireResponsibleProfessionalAndTemplatesAreValidated()throws Exception{
  Fixture f=fixture();var input=Map.of("consultationId",f.visit(),"dueAt",Instant.now().plusSeconds(7200).toString());var first=body(post(f,"/follow-ups",input).andExpect(status().isOk()).andReturn());post(f,"/follow-ups",input).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(first.path("id").asText()));
  put(f,"/rules/APPOINTMENT/INTERNAL",Map.of("enabled",true,"leadMinutes",60,"subject","Asunto","body","{diagnosis}","expectedVersion",0,"reason","Inválida")).andExpect(status().isUnprocessableEntity());
  rule(f,"APPOINTMENT","INTERNAL",true);put(f,"/rules/APPOINTMENT/INTERNAL",Map.of("enabled",true,"leadMinutes",60,"subject","Asunto","body","Texto","expectedVersion",0,"reason","Versión vieja")).andExpect(status().isConflict());
  get(f,"/follow-ups").andExpect(status().isOk());post(f,"/follow-ups/"+first.path("id").asText()+"/complete",Map.of()).andExpect(status().isOk());
 }
 private void drain(NotificationWorker w){for(int i=0;i<1000&&w.processOne();i++){} }
 private String state(long id){return db.queryForObject("SELECT estado FROM notificacion WHERE id=?",String.class,id);}private String code(long id){return db.queryForObject("SELECT codigo FROM notificacion WHERE id=?",String.class,id);}
 private long job(Fixture f,String type){return db.queryForObject("SELECT MAX(id) FROM notificacion WHERE sucursal_id=? AND tipo=?",Long.class,f.branch(),type);}
 private void rule(Fixture f,String type,String channel,boolean enabled)throws Exception{get(f,"/context").andExpect(status().isOk());long version=db.queryForObject("SELECT version FROM notificacion_regla WHERE sucursal_id=? AND tipo=? AND canal=?",Long.class,f.branch(),type,channel);put(f,"/rules/"+type+"/"+channel,Map.of("enabled",enabled,"leadMinutes",type.equals("HOSPITALIZATION")?60:2880,"subject","Recordatorio","body","{clinic}: {date} {time}","expectedVersion",version,"reason","Prueba automatizada")).andExpect(status().isOk());}
 private void ownerOptIn(Fixture f)throws Exception{put(f,"/owners/"+f.owner()+"/preferences/APPOINTMENT/EMAIL",Map.of("enabled",true,"consent","Consentimiento ficticio")).andExpect(status().isOk());}
 private void authorize(Fixture f)throws Exception{put(f,"/email-authorization",Map.of("authorized",true,"reason","Solo adaptador falso de pruebas","confirmation","AUTORIZO ENVÍOS REALES POR CORREO")).andExpect(status().isOk());}
 private ResultActions post(Fixture f,String path,Object input)throws Exception{return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/notifications"+path).header("Authorization",f.actor().bearer()).header("X-Branch-Id",f.branch()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)));}
 private ResultActions put(Fixture f,String path,Object input)throws Exception{return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/notifications"+path).header("Authorization",f.actor().bearer()).header("X-Branch-Id",f.branch()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)));}
 private ResultActions get(Fixture f,String path)throws Exception{return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/notifications"+path).header("Authorization",f.actor().bearer()).header("X-Branch-Id",f.branch()));}
 private JsonNode body(MvcResult result)throws Exception{return json.readTree(result.getResponse().getContentAsString());}
 private long last(){return db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);}
 private Fixture fixture()throws Exception{Staff a=staff(false);return new TransactionTemplate(manager).execute(status->{
  db.update("INSERT INTO sucursal(codigo,nombre) VALUES (?,?)","N"+UUID.randomUUID().toString().replace("-",""),"Clínica ficticia");long branch=last();
  db.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo='VETERINARIAN'",a.id());
  db.update("INSERT INTO veterinario(usuario_id,activo) VALUES (?,TRUE)",a.id());long vet=last();
  db.update("INSERT INTO propietario(nombre,apellidos,correo) VALUES ('Responsable','Ficticio','owner@example.invalid')");long owner=last();
  long species=db.queryForObject("SELECT id FROM especie WHERE nombre='Perro'",Long.class);
  db.update("INSERT INTO mascota(codigo,nombre,especie_id,precision_nacimiento,sucursal_id) VALUES (?,'Paciente ficticio',?,'DESCONOCIDA',?)",UUID.randomUUID().toString(),species,branch);long pet=last();
  db.update("INSERT INTO responsabilidad(mascota_id,propietario_id,desde) VALUES (?,?,UTC_TIMESTAMP(6))",pet,owner);
  db.update("INSERT INTO expediente(mascota_id) VALUES (?)",pet);long record=last();
  db.update("INSERT INTO consulta(expediente_id,mascota_id,veterinario_id,motivo,sucursal_id) VALUES (?,?,?,'Prueba',?)",record,pet,vet,branch);long visit=last();
  db.update("INSERT INTO cita(mascota_id,propietario_id,veterinario_id,inicio,fin,motivo,estado,sucursal_id) VALUES (?,?,?,DATE_ADD(UTC_TIMESTAMP(6),INTERVAL 1 HOUR),DATE_ADD(UTC_TIMESTAMP(6),INTERVAL 2 HOUR),'Prueba','PENDING',?)",pet,owner,vet,branch);long appointment=last();
  db.update("INSERT INTO producto(sku,nombre,unidad,minimo,control_lote,requiere_receta) VALUES (?,'Producto ficticio','unidad',3,TRUE,FALSE)",UUID.randomUUID().toString());long product=last();
  var tomorrow=LocalDate.now(ZoneId.of("America/Mexico_City")).plusDays(1);db.update("INSERT INTO lote(producto_id,codigo,caduca_en,tipo) VALUES (?,'PRUEBA',?,'PROPIO')",product,tomorrow);long lot=last();db.update("INSERT INTO existencia(lote_id,sucursal_id,cantidad) VALUES (?,?,1)",lot,branch);
  for(String kind:List.of("VACUNA","DESPARASITACION"))db.update("INSERT INTO aplicacion(consulta_id,producto_id,lote_id,veterinario_id,tipo,origen,aplicado_en,dosis,unidad,via,proxima_fecha,sucursal_id) VALUES (?,?,?,?,?,'PROPIO',UTC_TIMESTAMP(6),1,'unidad','Registro de prueba',?,?)",visit,product,lot,vet,kind,tomorrow,branch);
  db.update("INSERT INTO hospitalizacion(consulta_id,mascota_id,veterinario_id,motivo,ingresado_en,creado_por) VALUES (?,?,?,'Prueba',DATE_SUB(UTC_TIMESTAMP(6),INTERVAL 3 HOUR),?)",visit,pet,vet,a.id());
  db.update("INSERT INTO notificacion_seguimiento(consulta_id,programado_en,creado_por) VALUES (?,DATE_ADD(UTC_TIMESTAMP(6),INTERVAL 1 HOUR),?)",visit,a.id());
  return new Fixture(a,branch,owner,pet,visit,appointment);
 });}
    private Staff staff(boolean doctor)throws Exception{
        String login=UUID.randomUUID().toString(),password=UUID.randomUUID().toString();
        accounts.saveAndFlush(new UserAccount(login,doctor?"Veterinario solicitante":"Personal de laboratorio",passwords.encode(password)));
        long id=db.queryForObject("SELECT id FROM usuario WHERE login=?",Long.class,login);
        db.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo=?",id,doctor?"RECEPTIONIST":"CASHIER");
        if(doctor){
            db.update("INSERT IGNORE INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo='RECEPTIONIST'",id);
            db.update("INSERT INTO veterinario(usuario_id,activo) VALUES (?,TRUE)",id);
        }
        if(!doctor)db.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo='ADMIN'",id);
        MvcResult csrf=mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        String header=csrf.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream().filter(value->value.startsWith("vet_csrf=")).findFirst().orElseThrow();
        String cookie=header.split(";",2)[0].substring("vet_csrf=".length());
        MvcResult grant=mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/login").cookie(new Cookie("vet_csrf",cookie))
                .header("X-XSRF-TOKEN",body(csrf).path("token").asText()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("login",login,"password",password)))).andExpect(status().isOk()).andReturn();
        long vet=doctor?db.queryForObject("SELECT id FROM veterinario WHERE usuario_id=?",Long.class,id):0;
        return new Staff(id,vet,"Bearer "+body(grant).path("accessToken").asText());
    }
}
