package com.vetmanager.surgery;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vetmanager.users.persistence.UserAccount;
import com.vetmanager.users.persistence.UserAccountRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.*;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("mysql")
@Testcontainers
class SurgeryIT {
    private static final String BASE="/api/v1/surgeries";
    @Container private static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("surgery_it").withUsername("surgery_it").withPassword(UUID.randomUUID().toString());
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry){
        com.vetmanager.testing.IsolatedDatabase.configure(registry,MYSQL);
        byte[] key=new SecureRandom().generateSeed(32);
        registry.add("VET_DB_URL",MYSQL::getJdbcUrl);registry.add("VET_DB_USER",MYSQL::getUsername);
        registry.add("VET_DB_PASSWORD",MYSQL::getPassword);
        registry.add("VET_JWT_KEY",()->Base64.getEncoder().encodeToString(key));
        registry.add("vet.agenda.zone",()->"America/Mexico_City");
    }
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired UserAccountRepository accounts;
    @Autowired PasswordEncoder passwords;
    record Staff(long id,long vet,String bearer){}
    record Patient(Staff staff,String pet,long consultation){}

    @Test
    void requiresConsentAssessmentAndReportAndProtectsRevokedDocuments()throws Exception{
        Staff doctor=staff(true),assistant=staff(false);
        Patient patient=patient(doctor);
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        JsonNode detail=body(plan(patient,Instant.now().plusSeconds(600)).andExpect(status().isCreated()).andReturn());
        String id=detail.path("surgery").path("id").asText(),path=BASE+"/"+id;
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION,assistant.bearer())).andExpect(status().isNotFound());
        db.update("UPDATE cirugia SET inicio_programado=UTC_TIMESTAMP(6)-INTERVAL 1 MINUTE WHERE id=?",id);
        transition(path,doctor,"IN_PROGRESS").andExpect(status().isConflict());
        postJson(path+"/preoperative",doctor,Map.of("occurredAt",Instant.now().toString(),"assessment","Evaluación de prueba",
                "cleared",false)).andExpect(status().isOk());
        transition(path,doctor,"IN_PROGRESS").andExpect(status().isConflict());
        postJson(path+"/preoperative",doctor,Map.of("occurredAt",Instant.now().toString(),"assessment","Nueva evaluación",
                "cleared",true,"reason","Actualización profesional")).andExpect(status().isOk());
        transition(path,doctor,"IN_PROGRESS").andExpect(status().isConflict());
        mvc.perform(multipart(path+"/documents").file(new MockMultipartFile("file","falso.pdf","application/pdf",new byte[]{1}))
                .param("category","CONSENT").param("signedBy","Responsable ficticio").param("signedAt",Instant.now().toString())
                .header(HttpHeaders.AUTHORIZATION,doctor.bearer())).andExpect(status().isUnsupportedMediaType());
        var bytes=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(4,4,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",bytes);
        JsonNode uploaded=body(mvc.perform(multipart(path+"/documents")
                .file(new MockMultipartFile("file","consentimiento.png","image/png",bytes.toByteArray()))
                .param("category","CONSENT").param("signedBy","Responsable ficticio").param("signedAt",Instant.now().toString())
                .header(HttpHeaders.AUTHORIZATION,doctor.bearer())).andExpect(status().isOk()).andReturn());
        String document=uploaded.path("consents").get(0).path("id").asText();
        long version=uploaded.path("surgery").path("version").asLong();
        postJson(path+"/team",doctor,Map.of("version",version,"userId",assistant.id(),"role","Auxiliar quirúrgico"))
                .andExpect(status().isOk());
        mvc.perform(get(path+"/documents/"+document).header(HttpHeaders.AUTHORIZATION,assistant.bearer()))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.CACHE_CONTROL,"no-store"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,org.hamcrest.Matchers.startsWith("attachment")))
                .andExpect(content().bytes(bytes.toByteArray()));
        transition(path,doctor,"IN_PROGRESS").andExpect(status().isOk()).andExpect(jsonPath("$.surgery.state").value("IN_PROGRESS"));
        var anesthesia=Map.of("occurredAt",Instant.now().toString(),"protocol","Protocolo ficticio registrado","monitoring","Observación ficticia");
        postJson(path+"/anesthesia",assistant,anesthesia).andExpect(status().isForbidden());
        postJson(path+"/anesthesia",doctor,anesthesia).andExpect(status().isOk());
        transition(path,doctor,"COMPLETED").andExpect(status().isConflict());
        postJson(path+"/reports",doctor,Map.of()).andExpect(status().isUnprocessableEntity());
        var report=new java.util.HashMap<String,Object>(Map.of("occurredAt",Instant.now().toString(),"procedure","Procedimiento de prueba",
                "findings","Hallazgo original","complications","Descripción registrada","outcome","Resultado registrado"));
        postJson(path+"/reports",doctor,report).andExpect(status().isOk());
        mvc.perform(delete("/api/v1/pets/"+patient.pet()).header(HttpHeaders.AUTHORIZATION,doctor.bearer()))
                .andExpect(status().isConflict());
        transition(path,doctor,"COMPLETED").andExpect(status().isOk()).andExpect(jsonPath("$.surgery.state").value("COMPLETED"));
        report.put("findings","Hallazgo corregido");
        postJson(path+"/reports",doctor,report).andExpect(status().isUnprocessableEntity());
        report.put("correctionReason","Aclaración del reporte");
        postJson(path+"/reports",doctor,report).andExpect(status().isOk());
        postJson(path+"/postoperative",assistant,Map.of("occurredAt",Instant.now().toString(),
                "evolution","Evolución de prueba","plan","Seguimiento indicado"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.events[0].actor").value("Auxiliar quirúrgico"));
        JsonNode current=body(mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION,doctor.bearer()))
                .andExpect(status().isOk()).andReturn());
        String member=current.path("team").get(0).path("id").asText();
        putJson(path+"/team/"+member+"/revoke",doctor,Map.of("version",current.path("surgery").path("version").asLong(),
                "reason","Fin de asignación")).andExpect(status().isOk());
        mvc.perform(get(path+"/documents/"+document).header(HttpHeaders.AUTHORIZATION,assistant.bearer())).andExpect(status().isNotFound());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM cirugia_evento WHERE cirugia_id=? AND tipo='REPORT'",Long.class,id)).isEqualTo(2);
        mvc.perform(get("/api/v1/medical-records/"+patient.pet()).header(HttpHeaders.AUTHORIZATION,doctor.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.timeline[?(@.type == 'SURGERY')]",org.hamcrest.Matchers.hasSize(12)));
    }

    @Test
    void serializesSchedulingAndKeepsCancelledHistory()throws Exception{
        Staff doctor=staff(true);
        Patient first=patient(doctor),second=patient(doctor);
        Instant start=Instant.now().plusSeconds(3600).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        var barrier=new CyclicBarrier(2);
        MvcResult a,b;
        try(var executor=Executors.newFixedThreadPool(2)){
            var left=executor.submit(()->{barrier.await(10,TimeUnit.SECONDS);return plan(first,start).andReturn();});
            var right=executor.submit(()->{barrier.await(10,TimeUnit.SECONDS);return plan(second,start).andReturn();});
            a=left.get(30,TimeUnit.SECONDS);b=right.get(30,TimeUnit.SECONDS);
        }
        assertThat(List.of(a.getResponse().getStatus(),b.getResponse().getStatus())).containsExactlyInAnyOrder(201,409);
        JsonNode winner=body(a.getResponse().getStatus()==201?a:b);
        String id=winner.path("surgery").path("id").asText(),path=BASE+"/"+id;
        plan(second,start.plusSeconds(7200)).andExpect(status().isCreated());
        putJson(path+"/schedule",doctor,Map.of("version",winner.path("surgery").path("version").asLong(),
                "startsAt",start.plusSeconds(7200).toString(),"duration",30,"reason","Intento de conflicto"))
                .andExpect(status().isConflict());
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION,doctor.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.surgery.schedule.startsAt").value(start.truncatedTo(java.time.temporal.ChronoUnit.MICROS).toString()));
        JsonNode moved=body(putJson(path+"/schedule",doctor,Map.of("version",winner.path("surgery").path("version").asLong(),
                "startsAt",start.plusSeconds(10800).toString(),"duration",30,"reason","Reprogramación ficticia"))
                .andExpect(status().isOk()).andReturn());
        putJson(path+"/status",doctor,Map.of("version",moved.path("surgery").path("version").asLong(),"state","CANCELLED"))
                .andExpect(status().isUnprocessableEntity());
        putJson(path+"/status",doctor,Map.of("version",moved.path("surgery").path("version").asLong(),"state","CANCELLED","reason","Motivo documentado"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.surgery.state").value("CANCELLED"));
        transition(path,doctor,"IN_PROGRESS").andExpect(status().isConflict());
        mvc.perform(get(BASE).header(HttpHeaders.AUTHORIZATION,doctor.bearer()).param("state","CANCELLED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        Staff other=staff(true);
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION,other.bearer())).andExpect(status().isNotFound());
    }

    private Staff staff(boolean doctor)throws Exception{
        String login=UUID.randomUUID().toString(),password=UUID.randomUUID().toString();
        accounts.saveAndFlush(new UserAccount(login,doctor?"Cirujano de prueba":"Auxiliar quirúrgico",passwords.encode(password)));
        long id=db.queryForObject("SELECT id FROM usuario WHERE login=?",Long.class,login);
        if(doctor){
            db.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo IN ('VETERINARIAN','RECEPTIONIST')",id);
            db.update("INSERT INTO veterinario(usuario_id,activo) VALUES (?,TRUE)",id);
        }else db.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo='ASSISTANT'",id);
        MvcResult csrf=mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        String header=csrf.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream().filter(value->value.startsWith("vet_csrf=")).findFirst().orElseThrow();
        String cookie=header.split(";",2)[0].substring("vet_csrf=".length());
        MvcResult grant=mvc.perform(post("/api/v1/auth/login").cookie(new Cookie("vet_csrf",cookie))
                .header("X-XSRF-TOKEN",body(csrf).path("token").asText()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("login",login,"password",password)))).andExpect(status().isOk()).andReturn();
        long vet=doctor?db.queryForObject("SELECT id FROM veterinario WHERE usuario_id=?",Long.class,id):0;
        return new Staff(id,vet,"Bearer "+body(grant).path("accessToken").asText());
    }
    private Patient patient(Staff staff)throws Exception{
        String owner=body(postJson("/api/v1/owners",staff,Map.of("firstName","Responsable","lastName",UUID.randomUUID().toString()))
                .andExpect(status().isCreated()).andReturn()).path("id").asText();
        long species=db.queryForObject("SELECT id FROM especie WHERE nombre='Perro'",Long.class);
        String pet=body(postJson("/api/v1/pets",staff,Map.of("name","Paciente quirúrgico ficticio","speciesId",species,
                "ownerId",owner,"sex","UNKNOWN","birthPrecision","DESCONOCIDA")).andExpect(status().isCreated()).andReturn()).path("id").asText();
        long consultation=body(postJson("/api/v1/consultations",staff,Map.of("petId",pet,"vetId",staff.vet(),"reason","Evaluación ficticia"))
                .andExpect(status().isCreated()).andReturn()).path("summary").path("id").asLong();
        return new Patient(staff,pet,consultation);
    }
    private ResultActions plan(Patient patient,Instant start)throws Exception{
        return postJson(BASE,patient.staff(),Map.of("consultationId",patient.consultation(),"procedure","Procedimiento ficticio",
                "startsAt",start.toString(),"duration",30));
    }
    private ResultActions transition(String path,Staff actor,String state)throws Exception{
        JsonNode current=body(mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION,actor.bearer())).andExpect(status().isOk()).andReturn());
        return putJson(path+"/status",actor,Map.of("version",current.path("surgery").path("version").asLong(),"state",state));
    }
    private ResultActions postJson(String path,Staff actor,Object input)throws Exception{
        return mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION,actor.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(input)));
    }
    private ResultActions putJson(String path,Staff actor,Object input)throws Exception{
        return mvc.perform(put(path).header(HttpHeaders.AUTHORIZATION,actor.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(input)));
    }
    private JsonNode body(MvcResult result)throws Exception{return json.readTree(result.getResponse().getContentAsString());}
}
