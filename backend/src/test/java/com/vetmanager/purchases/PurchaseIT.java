package com.vetmanager.purchases;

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
class PurchaseIT {
    private static final String BASE="/api/v1/purchases";
    @Container private static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("purchase_it").withUsername("lab_it").withPassword(UUID.randomUUID().toString());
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
    void receivesPartiallyAndTotallyWithCostsAndReturnsWithoutReopening()throws Exception{
        Staff a=staff(false);String supplier=supplier(a),p=product(a,true),p2=product(a,false);
        JsonNode order=draft(a,supplier,List.of(line(p,"5","2.5"),line(p2,"2","3")));
        String id=order.path("order").path("id").asText();
        assertThat(stock(p)).isEqualByComparingTo("0");
        order=submit(a,order);assertThat(stock(p)).isEqualByComparingTo("0");
        String l=order.path("lines").get(0).path("id").asText(),l2=order.path("lines").get(1).path("id").asText();
        var receipt=receipt(order,List.of(receiptLine(l,"2","2.75","LOTE-A",10),receiptLine(l2,"2","3",null,0)));
        order=body(postJson(BASE+"/orders/"+id+"/receipts",a,receipt).andExpect(status().isOk()).andExpect(jsonPath("$.order.state").value("PARTIALLY_RECEIVED")).andReturn());
        postJson(BASE+"/orders/"+id+"/receipts",a,receipt).andExpect(status().isOk());
        assertThat(stock(p)).isEqualByComparingTo("2");
        assertThat(new java.math.BigDecimal(order.path("receivedCost").asText())).isEqualByComparingTo("11.5");
        JsonNode source=order.path("receipts").get(1);
        var back=returnInput(order,source.path("id").asText(),"1");
        order=body(postJson(BASE+"/orders/"+id+"/returns",a,back).andExpect(status().isOk()).andReturn());
        postJson(BASE+"/orders/"+id+"/returns",a,back).andExpect(status().isOk());
        assertThat(stock(p)).isEqualByComparingTo("1");
        assertThat(new java.math.BigDecimal(order.path("returnedCost").asText())).isEqualByComparingTo("2.75");
        var finalReceipt=receipt(order,List.of(receiptLine(l,"3","3.125","LOTE-B",20)));
        order=body(postJson(BASE+"/orders/"+id+"/receipts",a,finalReceipt).andExpect(status().isOk()).andExpect(jsonPath("$.order.state").value("RECEIVED")).andReturn());
        assertThat(stock(p)).isEqualByComparingTo("4");
        postJson(BASE+"/orders/"+id+"/receipts",a,receipt(order,List.of(receiptLine(l,"1","1","LOTE-C",30)))).andExpect(status().isConflict());
        postJson(BASE+"/orders/"+id+"/returns",a,returnInput(order,source.path("id").asText(),"2")).andExpect(status().isConflict());
        postJson(BASE+"/orders/"+id+"/cancel",a,change(order)).andExpect(status().isConflict());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM recepcion_compra WHERE orden_id=?",Integer.class,id)).isEqualTo(2);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM compra_evento WHERE orden_id=?",Integer.class,id)).isEqualTo(5);
    }
    @Test
    void rollsBackWholeReceiptOnOverdeliveryExpiredLotAndConflictingExpiry()throws Exception{
        Staff a=staff(false);String p=product(a,true);JsonNode order=submit(a,draft(a,supplier(a),List.of(line(p,"4","1"))));
        String id=order.path("order").path("id").asText(),l=order.path("lines").get(0).path("id").asText();
        postJson(BASE+"/orders/"+id+"/receipts",a,receipt(order,List.of(receiptLine(l,"2","1","ROLLBACK",20),receiptLine(l,"3","1","TOO-MUCH",20))))
            .andExpect(status().isConflict());
        assertThat(stock(p)).isEqualByComparingTo("0");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM lote WHERE producto_id=?",Integer.class,p)).isZero();
        postJson(BASE+"/orders/"+id+"/receipts",a,receipt(order,List.of(receiptLine(l,"1","1","EXPIRED",-1)))).andExpect(status().isUnprocessableEntity());
        postJson(BASE+"/orders/"+id+"/receipts",a,receipt(order,List.of(receiptLine("999999999","1","1","WRONG",20)))).andExpect(status().isUnprocessableEntity());
        order=body(postJson(BASE+"/orders/"+id+"/receipts",a,receipt(order,List.of(receiptLine(l,"1","1","SAME",20))))
            .andExpect(status().isOk()).andReturn());
        postJson(BASE+"/orders/"+id+"/receipts",a,receipt(order,List.of(receiptLine(l,"1","1","SAME",21)))).andExpect(status().isConflict());
        assertThat(stock(p)).isEqualByComparingTo("1");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM recepcion_compra WHERE orden_id=?",Integer.class,id)).isEqualTo(1);
    }
    @Test
    void concurrentReceiptsAndReturnsRespectVersionsAndPhysicalStock()throws Exception{
        Staff a=staff(false),b=staff(false);String p=product(a,true);JsonNode order=submit(a,draft(a,supplier(a),List.of(line(p,"1","1"))));
        String id=order.path("order").path("id").asText(),l=order.path("lines").get(0).path("id").asText();
        var first=receipt(order,List.of(receiptLine(l,"1","1","LAST",20)));var second=receipt(order,List.of(receiptLine(l,"1","1","LAST",20)));
        var barrier=new CyclicBarrier(2);
        try(var executor=Executors.newFixedThreadPool(2)){
            var left=executor.submit(()->{barrier.await(10,TimeUnit.SECONDS);return postJson(BASE+"/orders/"+id+"/receipts",a,first).andReturn().getResponse().getStatus();});
            var right=executor.submit(()->{barrier.await(10,TimeUnit.SECONDS);return postJson(BASE+"/orders/"+id+"/receipts",b,second).andReturn().getResponse().getStatus();});
            assertThat(List.of(left.get(30,TimeUnit.SECONDS),right.get(30,TimeUnit.SECONDS))).containsExactlyInAnyOrder(200,409);
        }
        order=getOrder(a,id);JsonNode source=order.path("receipts").get(0);
        postJson("/api/v1/inventory/out",a,Map.of("operationId",UUID.randomUUID(),"productId",p,"purpose","SALE","quantity","1","reason","Venta de prueba"))
            .andExpect(status().isOk());
        postJson(BASE+"/orders/"+id+"/returns",a,returnInput(order,source.path("id").asText(),"1")).andExpect(status().isConflict());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM devolucion_compra WHERE orden_id=?",Integer.class,id)).isZero();
    }
    @Test
    void supplierCrudDraftEditingCancellationAndPermissionsPreserveHistory()throws Exception{
        Staff a=staff(false),reader=staff(true);String supplier=supplier(a),p=product(a,false);
        JsonNode draft=draft(a,supplier,List.of(line(p,"2","1")));String id=draft.path("order").path("id").asText();
        var edit=draftInput(supplier,List.of(line(p,"3","1.25")));edit.put("expectedVersion",0);
        draft=body(putJson(BASE+"/orders/"+id,a,edit).andExpect(status().isOk()).andReturn());
        putJson(BASE+"/orders/"+id,a,edit).andExpect(status().isOk());
        draft=submit(a,draft);
        putJson(BASE+"/orders/"+id,a,draftInput(supplier,List.of(line(p,"4","1")))).andExpect(status().isConflict());
        String l=draft.path("lines").get(0).path("id").asText();
        draft=body(postJson(BASE+"/orders/"+id+"/receipts",a,receipt(draft,List.of(receiptLine(l,"1","1.25",null,0)))).andExpect(status().isOk()).andReturn());
        draft=body(postJson(BASE+"/orders/"+id+"/cancel",a,change(draft)).andExpect(status().isOk()).andExpect(jsonPath("$.order.state").value("CANCELLED")).andReturn());
        postJson(BASE+"/orders/"+id+"/receipts",a,receipt(draft,List.of(receiptLine(l,"1","1",null,0)))).andExpect(status().isConflict());
        postJson(BASE+"/orders/"+id+"/returns",a,returnInput(draft,draft.path("receipts").get(0).path("id").asText(),"1")).andExpect(status().isOk());
        mvc.perform(get(BASE+"/orders")).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE+"/orders").header(HttpHeaders.AUTHORIZATION,reader.bearer())).andExpect(status().isForbidden());
        db.update("INSERT INTO rol_permiso(rol_id,permiso_id) SELECT r.id,p.id FROM rol r CROSS JOIN permiso p WHERE r.codigo='VETERINARIAN' AND p.codigo='PURCHASE_READ'");
        mvc.perform(get(BASE+"/orders/"+id).header(HttpHeaders.AUTHORIZATION,reader.bearer())).andExpect(status().isOk());
        postJson(BASE+"/orders/"+id+"/returns",reader,returnInput(draft,draft.path("receipts").get(0).path("id").asText(),"1")).andExpect(status().isForbidden());
        mvc.perform(delete(BASE+"/suppliers/"+supplier).header(HttpHeaders.AUTHORIZATION,a.bearer()).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("expectedVersion",0,"reason","Baja lógica de prueba")))).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        mvc.perform(get(BASE+"/orders/"+id).header(HttpHeaders.AUTHORIZATION,a.bearer())).andExpect(status().isOk());
        putJson(BASE+"/suppliers/"+supplier,a,Map.of("name","Proveedor reactivado "+UUID.randomUUID(),"phone","+525512345678","email","test@example.invalid","active",true,"version",1,"reason","Reactivar"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM proveedor WHERE id=?",Integer.class,supplier)).isEqualTo(1);
    }
    private String supplier(Staff a)throws Exception{
        return body(postJson(BASE+"/suppliers",a,Map.of("name","Proveedor ficticio "+UUID.randomUUID(),"active",true,"version",0,"reason","Alta de prueba"))
            .andExpect(status().isCreated()).andReturn()).path("id").asText();
    }
    private String product(Staff a,boolean controlled)throws Exception{
        return body(postJson("/api/v1/inventory/products",a,Map.of("sku","P-"+UUID.randomUUID().toString().toUpperCase(java.util.Locale.ROOT),"name","Producto ficticio","unit","unidad","minimum","0","lotControlled",controlled,"active",true,"version",0,"reason","Alta de prueba"))
            .andExpect(status().isCreated()).andReturn()).path("id").asText();
    }
    private Map<String,Object> line(String product,String quantity,String cost){return Map.of("productId",product,"quantity",quantity,"unitCost",cost);}
    private java.util.HashMap<String,Object> draftInput(String supplier,List<Map<String,Object>> lines){
        return new java.util.HashMap<>(Map.of("operationId",UUID.randomUUID(),"supplierId",supplier,"currency","MXN","notes","Orden ficticia","expectedVersion",0,"lines",lines));
    }
    private JsonNode draft(Staff a,String supplier,List<Map<String,Object>> lines)throws Exception{
        return body(postJson(BASE+"/orders",a,draftInput(supplier,lines)).andExpect(status().isCreated()).andReturn());
    }
    private JsonNode submit(Staff a,JsonNode order)throws Exception{
        return body(postJson(BASE+"/orders/"+order.path("order").path("id").asText()+"/submit",a,change(order)).andExpect(status().isOk()).andReturn());
    }
    private Map<String,Object> change(JsonNode order){return Map.of("operationId",UUID.randomUUID(),"expectedVersion",order.path("order").path("version").asLong(),"reason","Cambio documentado");}
    private Map<String,Object> receiptLine(String line,String quantity,String cost,String batch,int days){
        var result=new java.util.HashMap<String,Object>(Map.of("orderLineId",line,"quantity",quantity,"unitCost",cost));
        if(batch!=null){result.put("batchCode",batch);result.put("expiresAt",java.time.LocalDate.now(java.time.ZoneId.of("America/Mexico_City")).plusDays(days).toString());}return result;
    }
    private Map<String,Object> receipt(JsonNode order,List<Map<String,Object>> lines){return Map.of("operationId",UUID.randomUUID(),"expectedVersion",order.path("order").path("version").asLong(),"reason","Entrega de prueba","lines",lines);}
    private Map<String,Object> returnInput(JsonNode order,String receipt,String quantity){return Map.of("operationId",UUID.randomUUID(),"expectedVersion",order.path("order").path("version").asLong(),"reason","Devolución de prueba","lines",List.of(Map.of("receiptLineId",receipt,"quantity",quantity)));}
    private JsonNode getOrder(Staff a,String id)throws Exception{return body(mvc.perform(get(BASE+"/orders/"+id).header(HttpHeaders.AUTHORIZATION,a.bearer())).andExpect(status().isOk()).andReturn());}
    private java.math.BigDecimal stock(String product){return db.queryForObject("SELECT COALESCE(SUM(e.cantidad),0) FROM existencia e JOIN lote l ON l.id=e.lote_id WHERE l.producto_id=?",java.math.BigDecimal.class,product);}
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

