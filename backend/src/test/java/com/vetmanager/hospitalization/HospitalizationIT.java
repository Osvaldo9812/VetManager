package com.vetmanager.hospitalization;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("mysql")
@Testcontainers
class HospitalizationIT {
    private static final String BASE="/api/v1/hospitalizations";
    @Container private static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("hospitalization_it").withUsername("hospital_it").withPassword(UUID.randomUUID().toString());
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        com.vetmanager.testing.IsolatedDatabase.configure(registry,MYSQL);
        byte[] key=new SecureRandom().generateSeed(32);
        registry.add("VET_DB_URL",MYSQL::getJdbcUrl);
        registry.add("VET_DB_USER",MYSQL::getUsername);
        registry.add("VET_DB_PASSWORD",MYSQL::getPassword);
        registry.add("VET_JWT_KEY",()->Base64.getEncoder().encodeToString(key));
        registry.add("vet.agenda.zone",()->"America/Mexico_City");
    }
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired UserAccountRepository accounts;
    @Autowired PasswordEncoder passwords;
    record Staff(long id,long vet,String bearer) {}
    record Case(Staff staff,String pet,long consultation) {}

    @Test
    void preventsConcurrentOccupancyAndPreservesTransfers() throws Exception {
        Case first=patient(),second=patient();
        long kennel=kennel(first.staff()),spare=kennel(first.staff()),destination=kennel(first.staff());
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        var barrier=new CyclicBarrier(2);
        MvcResult left,right;
        try(var executor=Executors.newFixedThreadPool(2)) {
            Callable<MvcResult> reserveFirst=()->{barrier.await(10,TimeUnit.SECONDS);return admit(first,kennel).andReturn();};
            Callable<MvcResult> reserveSecond=()->{barrier.await(10,TimeUnit.SECONDS);return admit(second,kennel).andReturn();};
            var a=executor.submit(reserveFirst);
            var b=executor.submit(reserveSecond);
            left=a.get(30,TimeUnit.SECONDS);right=b.get(30,TimeUnit.SECONDS);
        }
        assertThat(List.of(left.getResponse().getStatus(),right.getResponse().getStatus())).containsExactlyInAnyOrder(201,409);
        Case winner=left.getResponse().getStatus()==201?first:second;
        Case loser=winner==first?second:first;
        MvcResult successful=winner==first?left:right;
        String id=body(successful).path("patient").path("id").asText();
        admit(loser,spare).andExpect(status().isCreated());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM hospitalizacion_estancia WHERE jaula_ocupada=?",Long.class,kennel)).isEqualTo(1);
        putJson(BASE+"/"+id+"/kennel",winner.staff(),Map.of("kennelId",spare)).andExpect(status().isConflict());
        mvc.perform(get(BASE+"/"+id).header(HttpHeaders.AUTHORIZATION,winner.staff().bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.patient.kennelId").value(Long.toString(kennel)))
                .andExpect(jsonPath("$.stays.length()").value(1));
        putJson(BASE+"/"+id+"/kennel",winner.staff(),Map.of("kennelId",destination)).andExpect(status().isOk())
                .andExpect(jsonPath("$.stays.length()").value(2))
                .andExpect(jsonPath("$.stays[1].endedAt").isNotEmpty());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM hospitalizacion_estancia WHERE jaula_ocupada=?",Long.class,kennel)).isZero();
        admit(winner,kennel).andExpect(status().isConflict());
        admin(winner.staff(),true);
        try {
            putJson(BASE+"/kennels/"+destination+"/status",winner.staff(),Map.of("active",false)).andExpect(status().isConflict());
            putJson(BASE+"/kennels/"+kennel+"/status",winner.staff(),Map.of("active",false)).andExpect(status().isNoContent());
            admit(patient(),kennel).andExpect(status().isConflict());
        } finally {admin(winner.staff(),false);}
    }

    @Test
    void recordsAssignedCareAndRequiresACompleteDischarge() throws Exception {
        Case patient=patient();
        long kennel=kennel(patient.staff());
        Staff owner=patient.staff();
        String id=body(admit(patient,kennel).andExpect(status().isCreated()).andReturn()).path("patient").path("id").asText();
        String detail=BASE+"/"+id;
        Staff assistant=staff(false);
        mvc.perform(get(detail).header(HttpHeaders.AUTHORIZATION,assistant.bearer())).andExpect(status().isNotFound());
        db.update("INSERT INTO consulta_acceso(consulta_id,usuario_id) VALUES (?,?)",patient.consultation(),assistant.id());
        mvc.perform(get(detail).header(HttpHeaders.AUTHORIZATION,assistant.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.canCare").value(true)).andExpect(jsonPath("$.canManage").value(false));
        var monitoring=new java.util.HashMap<String,Object>(Map.of("occurredAt","2020-01-01T00:00:00Z",
                "weight",5.25,"temperature",38.1,"heartRate",100,"respiratoryRate",22,"notes","Evolución ficticia"));
        postJson(detail+"/monitoring",assistant,monitoring).andExpect(status().isUnprocessableEntity());
        monitoring.put("occurredAt",Instant.now().plusSeconds(60).toString());
        postJson(detail+"/monitoring",assistant,monitoring).andExpect(status().isUnprocessableEntity());
        monitoring.put("occurredAt",Instant.now().toString());
        postJson(detail+"/monitoring",assistant,monitoring).andExpect(status().isOk())
                .andExpect(jsonPath("$.monitoring[0].actor").value("Auxiliar de prueba"))
                .andExpect(jsonPath("$.monitoring[0].recordedAt").isNotEmpty());
        assertThat(db.queryForObject("SELECT autor_id FROM mascota_peso WHERE mascota_id=?",Long.class,patient.pet())).isEqualTo(assistant.id());
        postJson(detail+"/feeding",assistant,Map.of("occurredAt",Instant.now().toString(),"food","Alimento de prueba",
                "amount","2.123456","unit","unidad","tolerance","Aceptación registrada","notes","Registro ficticio"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.feeding[0].amount").value("2.123456"));
        String prescription=prescribe(patient);
        long order=db.queryForObject("""
                SELECT i.id FROM receta_indicacion i JOIN receta_version rv ON rv.id=i.version_id
                WHERE rv.receta_id=? AND rv.numero=1
                """,Long.class,prescription);
        postJson(detail+"/medication",assistant,Map.of("occurredAt",Instant.now().toString(),"prescriptionItemId",order,"dose","2"))
                .andExpect(status().isUnprocessableEntity());
        postJson(detail+"/medication",assistant,Map.of("occurredAt",Instant.now().toString(),"prescriptionItemId",order,"dose","1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.medication[0].dose").value("1.000000"))
                .andExpect(jsonPath("$.medication[0].actor").value("Auxiliar de prueba"));
        postJson("/api/v1/prescriptions/"+prescription+"/corrections",owner,Map.of("expectedVersion",1,
                "reason","Aclaración ficticia","content",prescriptionContent("1.5"))).andExpect(status().isCreated());
        postJson(detail+"/medication",assistant,Map.of("occurredAt",Instant.now().toString(),"prescriptionItemId",order,"dose","1"))
                .andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/pets/"+patient.pet()).header(HttpHeaders.AUTHORIZATION,owner.bearer()))
                .andExpect(status().isConflict());
        postJson(detail+"/discharge",owner,Map.of()).andExpect(status().isUnprocessableEntity());
        var discharge=Map.of("condition","Condición registrada","summary","Resumen ficticio","instructions","Indicaciones del profesional",
                "followUpDate",LocalDate.now().plusDays(1).toString());
        postJson(detail+"/discharge",assistant,discharge).andExpect(status().isForbidden());
        postJson(detail+"/discharge",owner,discharge).andExpect(status().isOk())
                .andExpect(jsonPath("$.canCare").value(false)).andExpect(jsonPath("$.canManage").value(false))
                .andExpect(jsonPath("$.discharge.summary").value("Resumen ficticio"))
                .andExpect(jsonPath("$.medication[0].dose").value("1.000000"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM hospitalizacion_estancia WHERE jaula_ocupada=?",Long.class,kennel)).isZero();
        postJson(detail+"/monitoring",owner,monitoring).andExpect(status().isConflict());
        mvc.perform(get(detail).header(HttpHeaders.AUTHORIZATION,assistant.bearer())).andExpect(status().isNotFound());
        admit(patient,kennel).andExpect(status().isCreated());
        mvc.perform(get(BASE).header(HttpHeaders.AUTHORIZATION,owner.bearer()).param("pet",patient.pet()).param("state","ALL"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/v1/medical-records/"+patient.pet()).header(HttpHeaders.AUTHORIZATION,owner.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.timeline[?(@.type == 'HOSPITALIZATION_DISCHARGE')]",org.hamcrest.Matchers.hasSize(1)));
    }

    private Staff staff(boolean veterinarian) throws Exception {
        String login=UUID.randomUUID().toString(),password=UUID.randomUUID().toString();
        accounts.saveAndFlush(new UserAccount(login,veterinarian?"Veterinario de prueba":"Auxiliar de prueba",passwords.encode(password)));
        long actor=db.queryForObject("SELECT id FROM usuario WHERE login=?",Long.class,login);
        if(veterinarian) {
            db.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo IN ('VETERINARIAN','RECEPTIONIST')",actor);
            db.update("INSERT INTO veterinario(usuario_id,activo,registro_profesional) VALUES (?,TRUE,'HOSP-DEMO')",actor);
        } else db.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo='ASSISTANT'",actor);
        MvcResult csrf=mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        String header=csrf.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream().filter(value->value.startsWith("vet_csrf=")).findFirst().orElseThrow();
        String cookie=header.split(";",2)[0].substring("vet_csrf=".length());
        MvcResult grant=mvc.perform(post("/api/v1/auth/login").cookie(new Cookie("vet_csrf",cookie))
                .header("X-XSRF-TOKEN",body(csrf).path("token").asText()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("login",login,"password",password)))).andExpect(status().isOk()).andReturn();
        long vet=veterinarian?db.queryForObject("SELECT id FROM veterinario WHERE usuario_id=?",Long.class,actor):0;
        return new Staff(actor,vet,"Bearer "+body(grant).path("accessToken").asText());
    }

    private Case patient() throws Exception {
        Staff staff=staff(true);
        String owner=body(postJson("/api/v1/owners",staff,Map.of("firstName","Responsable","lastName",UUID.randomUUID().toString()))
                .andExpect(status().isCreated()).andReturn()).path("id").asText();
        long species=db.queryForObject("SELECT id FROM especie WHERE nombre='Perro'",Long.class);
        String pet=body(postJson("/api/v1/pets",staff,Map.of("name","Paciente ficticio","speciesId",species,"ownerId",owner,
                "sex","UNKNOWN","birthPrecision","DESCONOCIDA")).andExpect(status().isCreated()).andReturn()).path("id").asText();
        long consultation=body(postJson("/api/v1/consultations",staff,Map.of("petId",pet,"vetId",staff.vet(),"reason","Atención ficticia"))
                .andExpect(status().isCreated()).andReturn()).path("summary").path("id").asLong();
        return new Case(staff,pet,consultation);
    }

    private long kennel(Staff staff) throws Exception {
        String code="HOSP-"+UUID.randomUUID().toString().substring(0,8);
        admin(staff,true);
        try {
            postJson(BASE+"/kennels",staff,Map.of("code",code,"description","Jaula de prueba"))
                    .andExpect(status().isCreated());
        } finally {admin(staff,false);}
        return db.queryForObject("SELECT id FROM jaula WHERE codigo=?",Long.class,code);
    }

    private String prescribe(Case patient) throws Exception {
        Staff staff=patient.staff();
        admin(staff,true);
        try {
            Long version=db.queryForObject("SELECT COALESCE(MAX(version),-1) FROM clinica_receta",Long.class);
            putJson("/api/v1/prescriptions/settings",staff,Map.of("clinic",Map.of("name","Clínica ficticia",
                    "address","Dirección ficticia","contact","Contacto ficticio"),"version",version)).andExpect(status().isOk());
        } finally {admin(staff,false);}
        return body(postJson("/api/v1/prescriptions",staff,Map.of("consultationId",patient.consultation(),
                "content",prescriptionContent("1"))).andExpect(status().isCreated()).andReturn()).path("id").asText();
    }

    private Map<String,Object> prescriptionContent(String dose) {
        return Map.of("treatment",Map.of("instructions","Indicaciones de prueba"),"items",List.of(Map.of(
                "medicine","Medicamento ficticio","dose",dose,"unit","unidad","route","Vía de prueba",
                "schedule",Map.of("frequency","Frecuencia indicada","duration","Duración indicada"),"instructions","Prueba")));
    }

    private void admin(Staff staff,boolean grant) {
        if(grant)db.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo='ADMIN'",staff.id());
        else db.update("DELETE FROM usuario_rol WHERE usuario_id=? AND rol_id=(SELECT id FROM rol WHERE codigo='ADMIN')",staff.id());
    }
    private ResultActions admit(Case patient,long kennel) throws Exception {
        return postJson(BASE,patient.staff(),Map.of("consultationId",patient.consultation(),"kennelId",kennel,"reason","Ingreso ficticio"));
    }
    private ResultActions postJson(String path,Staff staff,Object value) throws Exception {
        return mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION,staff.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(value)));
    }
    private ResultActions putJson(String path,Staff staff,Object value) throws Exception {
        return mvc.perform(put(path).header(HttpHeaders.AUTHORIZATION,staff.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(value)));
    }
    private JsonNode body(MvcResult result) throws Exception {return json.readTree(result.getResponse().getContentAsString());}
}
