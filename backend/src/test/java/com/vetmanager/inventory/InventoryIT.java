package com.vetmanager.inventory;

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
class InventoryIT {
    private static final String BASE="/api/v1/inventory";
    @Container private static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("inventory_it").withUsername("lab_it").withPassword(UUID.randomUUID().toString());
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

    @Test
    void fefoExpiryIdempotencyAndStaleCounts()throws Exception{
        Staff actor=staff(false),reader=staff(true);
        String product=product(actor,true);
        String expired=batch(actor,product,-1),early=batch(actor,product,5),late=batch(actor,product,40);
        entry(actor,product,expired,"4");entry(actor,product,early,"2.123456");entry(actor,product,late,"3");
        mvc.perform(get(BASE+"/products/"+product+"/fefo?quantity=3").header(HttpHeaders.AUTHORIZATION,actor.bearer()))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].batchId").value(early))
            .andExpect(jsonPath("$[1].quantity").value("0.876544"));
        var bad=out(product,expired,"SALE","1");
        postJson(BASE+"/out",actor,bad).andExpect(status().isConflict());
        postJson(BASE+"/out",reader,bad).andExpect(status().isForbidden());
        mvc.perform(get(BASE+"/reports/stock.csv").header(HttpHeaders.AUTHORIZATION,reader.bearer())).andExpect(status().isForbidden());
        long version=db.queryForObject("SELECT version FROM existencia WHERE lote_id=?",Long.class,early);
        var sale=out(product,null,"SALE","3");
        postJson(BASE+"/out",actor,sale).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        postJson(BASE+"/out",actor,sale).andExpect(status().isOk());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM movimiento_stock WHERE operacion_id=?",Integer.class,sale.get("operationId"))).isEqualTo(2);
        sale.put("quantity","1");postJson(BASE+"/out",actor,sale).andExpect(status().isConflict());
        postJson(BASE+"/adjustments",actor,Map.of("operationId",UUID.randomUUID(),"productId",product,"batchId",early,"counted","1","expectedVersion",version,"reason","Conteo obsoleto"))
            .andExpect(status().isConflict());
        postJson(BASE+"/out",actor,out(product,expired,"DISPOSAL","4")).andExpect(status().isOk());
        String retry=UUID.randomUUID().toString();
        var receipt=Map.of("operationId",retry,"productId",product,"batchId",early,"quantity","0.000001","reason","Recepci�n exacta");
        postJson(BASE+"/entries",actor,receipt).andExpect(status().isOk());
        postJson(BASE+"/entries",actor,receipt).andExpect(status().isOk());
        assertThat(db.queryForObject("SELECT cantidad FROM existencia WHERE lote_id=?",java.math.BigDecimal.class,early)).isEqualByComparingTo("0.000001");
        mvc.perform(get(BASE+"/reports/stock.csv").header(HttpHeaders.AUTHORIZATION,actor.bearer())).andExpect(status().isOk());
        mvc.perform(get(BASE+"/products")).andExpect(status().isUnauthorized());
    }
    @Test
    void concurrentSalesCannotOversellAndFailedAllocationChangesNothing()throws Exception{
        Staff a=staff(false),b=staff(false);String product=product(a,true),lot=batch(a,product,20);
        entry(a,product,lot,"1");
        postJson(BASE+"/out",a,out(product,null,"SALE","2")).andExpect(status().isConflict());
        var barrier=new CyclicBarrier(2);
        try(var executor=Executors.newFixedThreadPool(2)){
            var left=executor.submit(()->{barrier.await(10,TimeUnit.SECONDS);return postJson(BASE+"/out",a,out(product,null,"SALE","1")).andReturn().getResponse().getStatus();});
            var right=executor.submit(()->{barrier.await(10,TimeUnit.SECONDS);return postJson(BASE+"/out",b,out(product,null,"SALE","1")).andReturn().getResponse().getStatus();});
            assertThat(List.of(left.get(30,TimeUnit.SECONDS),right.get(30,TimeUnit.SECONDS))).containsExactlyInAnyOrder(200,409);
        }
        assertThat(db.queryForObject("SELECT cantidad FROM existencia WHERE lote_id=?",java.math.BigDecimal.class,lot)).isEqualByComparingTo("0");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM movimiento_stock WHERE producto_id=?",Integer.class,product)).isEqualTo(2);
    }
    @Test
    void nonLotEntriesAndAdjustmentsPreserveLedger()throws Exception{
        Staff a=staff(false);String product=product(a,false);
        postJson(BASE+"/entries",a,Map.of("operationId",UUID.randomUUID(),"productId",product,"quantity","10","reason","Apertura documentada"))
            .andExpect(status().isOk());
        JsonNode detail=body(mvc.perform(get(BASE+"/products/"+product).header(HttpHeaders.AUTHORIZATION,a.bearer())).andExpect(status().isOk()).andReturn());
        JsonNode lot=detail.path("batches").get(0);
        postJson(BASE+"/adjustments",a,Map.of("operationId",UUID.randomUUID(),"productId",product,"batchId",lot.path("id").asText(),"counted","8.5","expectedVersion",lot.path("version").asLong(),"reason","Conteo f�sico"))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].delta").value("-1.500000"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM movimiento_stock WHERE producto_id=?",Integer.class,product)).isEqualTo(2);
    }
    record Patient(String pet,long consultation){}
    @Test
    void clinicalApplicationAndWithdrawalCommitOrRollbackTogether()throws Exception{
        Staff doctor=staff(true);
        db.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo='ADMIN'",doctor.id());
        Patient patient=patient(doctor);String sku="CL-"+UUID.randomUUID().toString().toUpperCase(java.util.Locale.ROOT);
        postJson("/api/v1/preventive/catalog/products",doctor,Map.of("sku",sku,"name","Vacuna ficticia","kind","VACUNA","manufacturer","Prueba","unit","ml","lotControlled",true)).andExpect(status().isCreated());
        String product=db.queryForObject("SELECT id FROM producto WHERE sku=?",Long.class,sku).toString();
        String lot=batch(doctor,product,30);entry(doctor,product,lot,"2");
        var input=new java.util.HashMap<String,Object>();input.put("consultationId",patient.consultation());input.put("productId",product);input.put("lotId",lot);
        input.put("appliedAt",Instant.now().minusSeconds(1).toString());input.put("dose","0.5");input.put("unit","dosis");input.put("route","Registro veterinario");
        postJson("/api/v1/preventive/applications",doctor,input).andExpect(status().isUnprocessableEntity());
        input.put("stockQuantity","3");
        postJson("/api/v1/preventive/applications",doctor,input).andExpect(status().isConflict());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM aplicacion WHERE producto_id=?",Integer.class,product)).isZero();
        input.put("stockQuantity","1.25");
        postJson("/api/v1/preventive/applications",doctor,input).andExpect(status().isCreated());
        assertThat(db.queryForObject("SELECT cantidad FROM existencia WHERE lote_id=?",java.math.BigDecimal.class,lot)).isEqualByComparingTo("0.75");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM movimiento_stock WHERE producto_id=? AND aplicacion_id IS NOT NULL",Integer.class,product)).isEqualTo(1);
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
    @Test
    void decimalValidationAndDatabaseConstraintsPreserveTheLedger()throws Exception{
        Staff a=staff(false);String product=product(a,true),lot=batch(a,product,30);
        for(String amount:List.of("0","-1","0.0000001"))postJson(BASE+"/entries",a,Map.of("operationId",UUID.randomUUID(),"productId",product,"batchId",lot,"quantity",amount,"reason","Entrada inválida")).andExpect(status().isUnprocessableEntity());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM movimiento_stock WHERE producto_id=?",Integer.class,product)).isZero();
        entry(a,product,lot,"2");long movement=db.queryForObject("SELECT id FROM movimiento_stock WHERE producto_id=?",Long.class,product);
        org.assertj.core.api.Assertions.assertThatThrownBy(()->db.update("INSERT INTO movimiento_stock(operacion_id,producto_id,lote_id,tipo,delta,antes,despues,motivo,producto_nombre,sku,unidad,creado_por,sucursal_id) SELECT operacion_id,producto_id,lote_id,tipo,delta,antes,despues,motivo,producto_nombre,sku,unidad,creado_por,sucursal_id FROM movimiento_stock WHERE id=?",movement)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(()->db.update("UPDATE existencia SET cantidad=-1 WHERE lote_id=? AND sucursal_id=1",lot)).isInstanceOf(org.springframework.jdbc.UncategorizedSQLException.class).satisfies(e->assertThat(((org.springframework.jdbc.UncategorizedSQLException)e).getSQLException().getErrorCode()).isEqualTo(3819));
        org.assertj.core.api.Assertions.assertThatThrownBy(()->db.update("DELETE FROM existencia WHERE lote_id=? AND sucursal_id=1",lot)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(db.queryForObject("SELECT cantidad FROM existencia WHERE lote_id=? AND sucursal_id=1",java.math.BigDecimal.class,lot)).isEqualByComparingTo("2");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM movimiento_stock WHERE producto_id=?",Integer.class,product)).isEqualTo(1);
    }
    private String product(Staff actor,boolean controlled)throws Exception{
        var input=new java.util.HashMap<String,Object>();
        input.put("sku","IT-"+UUID.randomUUID());input.put("name","Producto ficticio");input.put("unit","unidad");input.put("minimum","2");
        input.put("lotControlled",controlled);input.put("active",true);input.put("version",0);input.put("reason","Alta ficticia");
        input.put("sku",input.get("sku").toString().toUpperCase(java.util.Locale.ROOT));
        return body(postJson(BASE+"/products",actor,input).andExpect(status().isCreated()).andReturn()).path("id").asText();
    }
    private String batch(Staff actor,String product,int days)throws Exception{
        return body(postJson(BASE+"/batches",actor,Map.of("productId",product,"code",UUID.randomUUID(),"expiresAt",java.time.LocalDate.now(java.time.ZoneId.of("America/Mexico_City")).plusDays(days).toString()))
            .andExpect(status().isCreated()).andReturn()).path("id").asText();
    }
    private void entry(Staff actor,String product,String batch,String quantity)throws Exception{
        postJson(BASE+"/entries",actor,Map.of("operationId",UUID.randomUUID(),"productId",product,"batchId",batch,"quantity",quantity,"reason","Recepci�n ficticia")).andExpect(status().isOk());
    }
    private java.util.HashMap<String,Object> out(String product,String batch,String purpose,String quantity){
        var input=new java.util.HashMap<String,Object>();input.put("operationId",UUID.randomUUID().toString());input.put("productId",product);
        if(batch!=null)input.put("batchId",batch);input.put("purpose",purpose);input.put("quantity",quantity);input.put("reason","Salida ficticia");return input;
    }
    private Staff staff(boolean doctor)throws Exception{
        String login=UUID.randomUUID().toString(),password=UUID.randomUUID().toString();
        accounts.saveAndFlush(new UserAccount(login,doctor?"Veterinario solicitante":"Personal de laboratorio",passwords.encode(password)));
        long id=db.queryForObject("SELECT id FROM usuario WHERE login=?",Long.class,login);
        db.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo=?",id,doctor?"VETERINARIAN":"PHARMACIST");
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
    private ResultActions postJson(String path,Staff actor,Object input)throws Exception{
        return mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION,actor.bearer()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)));
    }
    private ResultActions putJson(String path,Staff actor,Object input)throws Exception{
        return mvc.perform(put(path).header(HttpHeaders.AUTHORIZATION,actor.bearer()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input)));
    }
    private JsonNode body(MvcResult result)throws Exception{return json.readTree(result.getResponse().getContentAsString());}
}

