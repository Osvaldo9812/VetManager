package com.vetmanager.laboratory;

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
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.*;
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
class LaboratoryIT {
    private static final String BASE="/api/v1/laboratory";
    @Container private static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("laboratory_it").withUsername("lab_it").withPassword(UUID.randomUUID().toString());
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry){
        com.vetmanager.testing.IsolatedDatabase.configure(registry,MYSQL);
        byte[] key=new SecureRandom().generateSeed(32);
        registry.add("VET_DB_URL",MYSQL::getJdbcUrl);registry.add("VET_DB_USER",MYSQL::getUsername);
        registry.add("VET_DB_PASSWORD",MYSQL::getPassword);registry.add("VET_JWT_KEY",()->Base64.getEncoder().encodeToString(key));
        registry.add("vet.agenda.zone",()->"America/Mexico_City");
    }
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired UserAccountRepository accounts;
    @Autowired PasswordEncoder passwords;
    record Staff(long id,long vet,String bearer){}
    record Catalog(long laboratory,long otherLaboratory,long method,long otherMethod,long sampleType,long wrongSample,long study,long test,long secondTest,long dog,long cat){}
    record Patient(String pet,long consultation){}

    @Test
    void preservesRawResultsAndReferencesAndRequiresVeterinaryReviewPerVersion()throws Exception{
        Staff doctor=staff(true),technician=staff(false);
        Catalog catalog=catalog(doctor);
        Patient patient=patient(doctor);
        String id=request(doctor,technician,patient,catalog);
        String path=BASE+"/orders/"+id;
        mvc.perform(get(BASE+"/orders")).andExpect(status().isUnauthorized());
        postJson(BASE+"/catalog/names/METHOD",technician,Map.of("name","No autorizado")).andExpect(status().isForbidden());
        transition(path,technician,"PROCESSING").andExpect(status().isConflict());
        postJson(path+"/samples",technician,Map.of("code","WRONG-"+id,"sampleTypeId",catalog.wrongSample(),
                "collectedAt",Instant.now().toString())).andExpect(status().isUnprocessableEntity());
        postJson(path+"/samples",technician,Map.of("code","PAST-"+id,"sampleTypeId",catalog.sampleType(),
                "collectedAt","2020-01-01T00:00:00Z")).andExpect(status().isUnprocessableEntity());
        String sampleCode="SAMPLE-"+UUID.randomUUID();
        var sample=Map.of("code",sampleCode,"sampleTypeId",catalog.sampleType(),"collectedAt",Instant.now().toString(),"notes","Muestra ficticia");
        postJson(path+"/samples",technician,sample).andExpect(status().isOk()).andExpect(jsonPath("$.order.state").value("COLLECTED"));
        postJson(path+"/samples",technician,sample).andExpect(status().isConflict());
        transition(path,technician,"PROCESSING").andExpect(status().isOk());
        transition(path,technician,"COMPLETED").andExpect(status().isConflict());
        var result=new java.util.HashMap<String,Object>();
        result.put("expectedVersion",0);result.put("observedAt",Instant.now().toString());result.put("notes","Informe ficticio");
        result.put("values",List.of(Map.of("testId",catalog.test(),"value","99999999999999.123456","unit","unidad")));
        postJson(path+"/results",technician,result).andExpect(status().isUnprocessableEntity());
        result.put("values",values(catalog,"unidad diferente","99999999999999.123456"));
        postJson(path+"/results",technician,result).andExpect(status().isUnprocessableEntity());
        result.put("values",values(catalog,"unidad","99999999999999.123456"));
        postJson(path+"/results",technician,result).andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].values[0].value").value("99999999999999.123456"))
                .andExpect(jsonPath("$.results[0].values[0].reference.lower").value("1.000000"))
                .andExpect(jsonPath("$.results[0].values[0].interpretation").doesNotExist())
                .andExpect(jsonPath("$.results[0].values[1].reference").doesNotExist());
        postJson(path+"/reviews",doctor,Map.of("resultVersion",1,"decision","ACCEPTED","comment","Revisión manual"))
                .andExpect(status().isConflict());
        transition(path,technician,"COMPLETED").andExpect(status().isOk());
        mvc.perform(delete("/api/v1/pets/"+patient.pet()).header(HttpHeaders.AUTHORIZATION,doctor.bearer()))
                .andExpect(status().isConflict());
        postJson(path+"/reviews",technician,Map.of("resultVersion",1,"decision","ACCEPTED","comment","Intento"))
                .andExpect(status().isForbidden());
        postJson(path+"/reviews",doctor,Map.of("resultVersion",1,"decision","ACCEPTED","comment","Revisión veterinaria explícita"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.results[0].review.decision").value("ACCEPTED"));
        admin(doctor,true);
        try{
            reference(doctor,catalog.test(),catalog.dog(),catalog.method(),catalog.laboratory(),1,"3","4")
                    .andExpect(status().isCreated());
        }finally{admin(doctor,false);}
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION,doctor.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].values[0].reference.lower").value("1.000000"));
        result.put("expectedVersion",1);result.put("correctionReason","Corrección del informe");
        result.put("observedAt",Instant.now().toString());result.put("values",values(catalog,"unidad","<1.25"));
        var barrier=new CyclicBarrier(2);
        try(var executor=Executors.newFixedThreadPool(2)){
            Callable<Integer> change=()->{barrier.await(10,TimeUnit.SECONDS);return postJson(path+"/results",technician,result).andReturn().getResponse().getStatus();};
            var left=executor.submit(change);var right=executor.submit(change);
            assertThat(List.of(left.get(30,TimeUnit.SECONDS),right.get(30,TimeUnit.SECONDS))).containsExactlyInAnyOrder(200,409);
        }
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION,doctor.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.canReview").value(true))
                .andExpect(jsonPath("$.results[0].version").value(2))
                .andExpect(jsonPath("$.results[0].review").doesNotExist())
                .andExpect(jsonPath("$.results[0].values[0].value").value("<1.25"))
                .andExpect(jsonPath("$.results[0].values[0].reference.lower").value("3.000000"))
                .andExpect(jsonPath("$.results[1].review.decision").value("ACCEPTED"))
                .andExpect(jsonPath("$.results[1].values[0].reference.lower").value("1.000000"));
        postJson(path+"/reviews",doctor,Map.of("resultVersion",1,"decision","ACCEPTED","comment","Versión anterior"))
                .andExpect(status().isConflict());
        postJson(path+"/reviews",doctor,Map.of("resultVersion",2,"decision","REQUIRES_CORRECTION","comment","Comentario profesional"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/medical-records/"+patient.pet()).header(HttpHeaders.AUTHORIZATION,doctor.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.timeline[?(@.type == 'LABORATORY')]",org.hamcrest.Matchers.not(org.hamcrest.Matchers.empty())));
    }

    @Test
    void protectsAttachmentsAndCancelsRequestsWithoutDeletingHistory()throws Exception{
        Staff doctor=staff(true),technician=staff(false),outsider=staff(false);
        Catalog catalog=catalog(doctor);Patient patient=patient(doctor);
        String id=request(doctor,technician,patient,catalog),path=BASE+"/orders/"+id;
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION,outsider.bearer())).andExpect(status().isNotFound());
        var png=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(4,4,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",png);
        JsonNode uploaded=body(mvc.perform(multipart(path+"/documents")
                .file(new MockMultipartFile("file","informe.png","image/png",png.toByteArray()))
                .header(HttpHeaders.AUTHORIZATION,technician.bearer())).andExpect(status().isOk()).andReturn());
        String document=uploaded.path("documents").get(0).path("id").asText();
        mvc.perform(get(path+"/documents/"+document).header(HttpHeaders.AUTHORIZATION,technician.bearer()))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.CACHE_CONTROL,"no-store"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,org.hamcrest.Matchers.startsWith("attachment")))
                .andExpect(content().bytes(png.toByteArray()));
        mvc.perform(get(path+"/documents/"+document).header(HttpHeaders.AUTHORIZATION,outsider.bearer())).andExpect(status().isNotFound());
        var pdf=new java.io.ByteArrayOutputStream();
        try(var report=new org.apache.pdfbox.pdmodel.PDDocument()){
            report.addPage(new org.apache.pdfbox.pdmodel.PDPage());report.save(pdf);
        }
        mvc.perform(multipart(path+"/documents").file(new MockMultipartFile("file","resultado.pdf","application/pdf",pdf.toByteArray()))
                .header(HttpHeaders.AUTHORIZATION,technician.bearer())).andExpect(status().isOk());
        mvc.perform(multipart(path+"/documents").file(new MockMultipartFile("file","falso.pdf","application/pdf",png.toByteArray()))
                .header(HttpHeaders.AUTHORIZATION,technician.bearer())).andExpect(status().isUnsupportedMediaType());
        JsonNode current=body(mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION,doctor.bearer())).andReturn());
        putJson(path+"/status",doctor,Map.of("version",current.path("order").path("version").asLong(),"state","CANCELLED"))
                .andExpect(status().isUnprocessableEntity());
        putJson(path+"/status",doctor,Map.of("version",current.path("order").path("version").asLong(),"state","CANCELLED","reason","Motivo documentado"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.order.state").value("CANCELLED"));
        postJson(path+"/samples",technician,Map.of("code","CANCEL-"+id,"sampleTypeId",catalog.sampleType(),"collectedAt",Instant.now().toString()))
                .andExpect(status().isConflict());
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION,doctor.bearer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.documents.length()").value(2))
                .andExpect(jsonPath("$.events[0].detail",org.hamcrest.Matchers.containsString("Motivo documentado")));
        mvc.perform(get(path+"/documents/"+document).header(HttpHeaders.AUTHORIZATION,technician.bearer())).andExpect(status().isOk());
    }

    private Catalog catalog(Staff doctor)throws Exception{
        String suffix=UUID.randomUUID().toString().substring(0,8).toUpperCase(java.util.Locale.ROOT);
        admin(doctor,true);
        try{
            long lab=name(doctor,"LABORATORY","Lab-"+suffix),lab2=name(doctor,"LABORATORY","Lab2-"+suffix);
            long method=name(doctor,"METHOD","Método-"+suffix),method2=name(doctor,"METHOD","Método2-"+suffix);
            long sample=name(doctor,"SAMPLE_TYPE","Muestra-"+suffix),wrong=name(doctor,"SAMPLE_TYPE","Otra-"+suffix);
            String code="EST-"+suffix;
            postJson(BASE+"/catalog/studies",doctor,Map.of("code",code,"name","Estudio "+suffix,"sampleTypeId",sample)).andExpect(status().isCreated());
            long study=db.queryForObject("SELECT id FROM lab_estudio WHERE codigo=?",Long.class,code);
            postJson(BASE+"/catalog/tests",doctor,Map.of("studyId",study,"code","P1","name","Prueba cuantitativa")).andExpect(status().isCreated());
            postJson(BASE+"/catalog/tests",doctor,Map.of("studyId",study,"code","P2","name","Prueba cualitativa")).andExpect(status().isCreated());
            long test=db.queryForObject("SELECT id FROM lab_prueba WHERE estudio_id=? AND codigo='P1'",Long.class,study);
            long second=db.queryForObject("SELECT id FROM lab_prueba WHERE estudio_id=? AND codigo='P2'",Long.class,study);
            long dog=db.queryForObject("SELECT id FROM especie WHERE nombre='Perro'",Long.class),cat=db.queryForObject("SELECT id FROM especie WHERE nombre='Gato'",Long.class);
            reference(doctor,test,dog,method,lab,0,"1","2").andExpect(status().isCreated());
            reference(doctor,test,dog,method,lab,0,"1","2").andExpect(status().isConflict());
            reference(doctor,test,cat,method,lab,0,"100","200").andExpect(status().isCreated());
            reference(doctor,test,dog,method2,lab,0,"300","400").andExpect(status().isCreated());
            reference(doctor,test,dog,method,lab2,0,"500","600").andExpect(status().isCreated());
            reference(doctor,test,dog,method,lab,1,"9","1").andExpect(status().isUnprocessableEntity());
            return new Catalog(lab,lab2,method,method2,sample,wrong,study,test,second,dog,cat);
        }finally{admin(doctor,false);}
    }
    private long name(Staff doctor,String kind,String name)throws Exception{
        postJson(BASE+"/catalog/names/"+kind,doctor,Map.of("name",name)).andExpect(status().isCreated());
        String table=switch(kind){case "LABORATORY"->"lab_laboratorio";case "METHOD"->"lab_metodo";default->"lab_tipo_muestra";};
        return db.queryForObject("SELECT id FROM "+table+" WHERE nombre=?",Long.class,name);
    }
    private ResultActions reference(Staff doctor,long test,long species,long method,long laboratory,int version,String lower,String upper)throws Exception{
        return postJson(BASE+"/catalog/references",doctor,Map.of("testId",test,"speciesId",species,"methodId",method,"laboratoryId",laboratory,
                "expectedVersion",version,"unit","unidad","lower",lower,"upper",upper,"text","Referencia de prueba"));
    }
    private List<Map<String,Object>> values(Catalog catalog,String unit,String value){
        return List.of(Map.of("testId",catalog.test(),"value",value,"unit",unit),
                Map.of("testId",catalog.secondTest(),"value","Texto literal informado","unit",""));
    }
    private String request(Staff doctor,Staff technician,Patient patient,Catalog catalog)throws Exception{
        return body(postJson(BASE+"/orders",doctor,Map.of("consultationId",patient.consultation(),"studyId",catalog.study(),
                "methodId",catalog.method(),"laboratoryId",catalog.laboratory(),"assignedTo",technician.id(),"reason","Solicitud ficticia"))
                .andExpect(status().isCreated()).andReturn()).path("order").path("id").asText();
    }
    private Staff staff(boolean doctor)throws Exception{
        String login=UUID.randomUUID().toString(),password=UUID.randomUUID().toString();
        accounts.saveAndFlush(new UserAccount(login,doctor?"Veterinario solicitante":"Personal de laboratorio",passwords.encode(password)));
        long id=db.queryForObject("SELECT id FROM usuario WHERE login=?",Long.class,login);
        db.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo=?",id,doctor?"VETERINARIAN":"ASSISTANT");
        if(doctor){
            db.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo='RECEPTIONIST'",id);
            db.update("INSERT INTO veterinario(usuario_id,activo) VALUES (?,TRUE)",id);
        }
        MvcResult csrf=mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        String header=csrf.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream().filter(value->value.startsWith("vet_csrf=")).findFirst().orElseThrow();
        String cookie=header.split(";",2)[0].substring("vet_csrf=".length());
        MvcResult grant=mvc.perform(post("/api/v1/auth/login").cookie(new Cookie("vet_csrf",cookie))
                .header("X-XSRF-TOKEN",body(csrf).path("token").asText()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("login",login,"password",password)))).andExpect(status().isOk()).andReturn();
        long vet=doctor?db.queryForObject("SELECT id FROM veterinario WHERE usuario_id=?",Long.class,id):0;
        return new Staff(id,vet,"Bearer "+body(grant).path("accessToken").asText());
    }
    private Patient patient(Staff doctor)throws Exception{
        String owner=body(postJson("/api/v1/owners",doctor,Map.of("firstName","Responsable","lastName",UUID.randomUUID().toString()))
                .andExpect(status().isCreated()).andReturn()).path("id").asText();
        long species=db.queryForObject("SELECT id FROM especie WHERE nombre='Perro'",Long.class);
        String pet=body(postJson("/api/v1/pets",doctor,Map.of("name","Paciente ficticio de laboratorio","speciesId",species,"ownerId",owner,
                "sex","UNKNOWN","birthPrecision","DESCONOCIDA")).andExpect(status().isCreated()).andReturn()).path("id").asText();
        long consultation=body(postJson("/api/v1/consultations",doctor,Map.of("petId",pet,"vetId",doctor.vet(),"reason","Atención ficticia"))
                .andExpect(status().isCreated()).andReturn()).path("summary").path("id").asLong();
        return new Patient(pet,consultation);
    }
    private void admin(Staff actor,boolean grant){
        if(grant)db.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo='ADMIN'",actor.id());
        else db.update("DELETE FROM usuario_rol WHERE usuario_id=? AND rol_id=(SELECT id FROM rol WHERE codigo='ADMIN')",actor.id());
    }
    private ResultActions transition(String path,Staff actor,String state)throws Exception{
        JsonNode current=body(mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION,actor.bearer())).andExpect(status().isOk()).andReturn());
        return putJson(path+"/status",actor,Map.of("version",current.path("order").path("version").asLong(),"state",state));
    }
    private ResultActions postJson(String path,Staff actor,Object input)throws Exception{
        return mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION,actor.bearer()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)));
    }
    private ResultActions putJson(String path,Staff actor,Object input)throws Exception{
        return mvc.perform(put(path).header(HttpHeaders.AUTHORIZATION,actor.bearer()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)));
    }
    private JsonNode body(MvcResult result)throws Exception{return json.readTree(result.getResponse().getContentAsString());}
}
