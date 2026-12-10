package com.vetmanager.billing;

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
@AutoConfigureMockMvc(print=org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint.NONE)
@ActiveProfiles("mysql")
@Testcontainers
class BillingIT {
    private static final String BASE="/api/v1/billing";
    @Container private static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("billing_it").withUsername("lab_it").withPassword(UUID.randomUUID().toString());
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry){
        com.vetmanager.testing.IsolatedDatabase.configure(registry,MYSQL);
        byte[] key=new SecureRandom().generateSeed(32);
        registry.add("VET_DB_URL",MYSQL::getJdbcUrl);registry.add("VET_DB_USER",MYSQL::getUsername);
        registry.add("VET_DB_PASSWORD",MYSQL::getPassword);registry.add("VET_JWT_KEY",()->Base64.getEncoder().encodeToString(key));
        registry.add("vet.fiscal.worker-enabled",()->"false");
        registry.add("vet.agenda.zone",()->"America/Mexico_City");
    }
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired UserAccountRepository accounts;
    @Autowired PasswordEncoder passwords;
    @Autowired BillingWorker worker;
    @Autowired TestGateway gateway;
    @org.springframework.boot.test.context.TestConfiguration
    static class AdapterConfig{
        @org.springframework.context.annotation.Bean @org.springframework.context.annotation.Primary TestGateway gateway(){return new TestGateway();}
    }
    static class TestGateway implements com.vetmanager.billing.pac.PacAdapter{
        final com.vetmanager.billing.pac.LocalTestPac delegate=new com.vetmanager.billing.pac.LocalTestPac();
        String fault="";int calls;final java.util.List<String> keys=new java.util.ArrayList<>();boolean disabled;boolean notReady;
        public Capabilities capabilities(){if(notReady)return new Capabilities("UNVERIFIED_LIVE","LIVE",true,false);return disabled?new Capabilities("PRODUCTION_NOT_CONFIGURED","LIVE",false,false):delegate.capabilities();}
        public Result execute(Request request){calls++;keys.add(request.requestKey());String f=fault;fault="";
            if(f.equals("REJECT"))throw new com.vetmanager.billing.pac.PacFailure("CFDI40161",false);
            Result result=delegate.execute(request);
            if(f.equals("TIMEOUT"))throw new com.vetmanager.billing.pac.PacFailure("PAC_TIMEOUT",true);
            if(f.equals("UNSAFE"))throw new RuntimeException("secret-must-never-be-stored");
            if(f.equals("XML"))return new Result(Outcome.TEST_VALIDATED,null,result.providerReference(),"<!DOCTYPE x [<!ENTITY z SYSTEM 'file:///private'>]><x>&z;</x>".getBytes(java.nio.charset.StandardCharsets.UTF_8),result.pdf(),null,"TEST_VALIDATED_NO_STAMP");
            return result;
        }
    }
    @org.junit.jupiter.api.BeforeEach void resetGateway(){gateway.fault="";gateway.calls=0;gateway.keys.clear();gateway.disabled=false;gateway.notReady=false;}
    record Staff(long id,long vet,String bearer){}



    @Test
    void backgroundWorkerRetainsInvoiceBranchAndRestoresCallerContext()throws Exception{
        Staff a=staff(false);JsonNode invoice=prepare(a);String id=invoice.path("invoice").path("id").asText();
        postJson(BASE+"/invoices/"+id+"/stamp",a,command(invoice)).andExpect(status().isAccepted());
        String code="B"+UUID.randomUUID().toString().replace("-","");
        db.update("INSERT INTO sucursal(codigo,nombre) VALUES (?,?)",code,"Fiscal de prueba");
        long branch=db.queryForObject("SELECT id FROM sucursal WHERE codigo=?",Long.class,code);
        // Isolated fixture: worker must resolve the sale branch, independent of the calling thread's default.
        db.update("UPDATE venta SET sucursal_id=? WHERE id=?",branch,invoice.path("invoice").path("saleId").asText());
        assertThat(com.vetmanager.branches.BranchScope.id()).isEqualTo(1);
        assertThat(worker.processOne()).isTrue();
        assertThat(com.vetmanager.branches.BranchScope.id()).isEqualTo(1);
        assertThat(db.queryForObject("SELECT estado FROM comprobante_fiscal WHERE id=?",String.class,id)).isEqualTo("TEST_VALIDATED");
        mvc.perform(get(BASE+"/invoices/"+id).header(HttpHeaders.AUTHORIZATION,a.bearer())).andExpect(status().isNotFound());
        mvc.perform(get(BASE+"/invoices/"+id).header(HttpHeaders.AUTHORIZATION,a.bearer()).header("X-Branch-Id",Long.toString(branch))).andExpect(status().isOk()).andExpect(jsonPath("$.invoice.state").value("TEST_VALIDATED"));
    }
    @Test
    void testProviderPersistsMarkedDocumentsWithoutFiscalUuidAndAuditsCancellation()throws Exception{
        Staff a=staff(false),reader=staff(true);JsonNode invoice=prepare(a);String id=invoice.path("invoice").path("id").asText();
        Map<String,Object> command=command(invoice);
        postJson(BASE+"/invoices/"+id+"/stamp",a,command).andExpect(status().isAccepted());
        postJson(BASE+"/invoices/"+id+"/stamp",a,command).andExpect(status().isAccepted());
        assertThat(gateway.calls).isZero();assertThat(worker.processOne()).isTrue();assertThat(gateway.calls).isEqualTo(1);
        invoice=getInvoice(a,id);assertThat(invoice.path("invoice").path("state").asText()).isEqualTo("TEST_VALIDATED");
        assertThat(invoice.path("invoice").path("uuid").isNull()).isTrue();assertThat(invoice.path("documents").size()).isEqualTo(2);
        for(JsonNode doc:invoice.path("documents")){
            String path=BASE+"/invoices/"+id+"/documents/"+doc.path("id").asText();
            mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION,reader.bearer())).andExpect(status().isForbidden());
            var response=mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION,a.bearer())).andExpect(status().isOk()).andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,org.hamcrest.Matchers.containsString("PRUEBA-SIN-VALIDEZ-FISCAL"))).andReturn().getResponse();
            if(doc.path("type").asText().equals("XML"))assertThat(response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).contains("SIN VALIDEZ FISCAL","urn:vetmanager:fiscal:test").doesNotContain("TimbreFiscalDigital","NoCertificado");
            else try(var pdf=org.apache.pdfbox.Loader.loadPDF(response.getContentAsByteArray())){assertThat(new org.apache.pdfbox.text.PDFTextStripper().getText(pdf)).contains("SIN VALIDEZ FISCAL","SIN UUID FISCAL");}
        }
        postJson(BASE+"/invoices/"+id+"/cancel",a,Map.of("operationId",UUID.randomUUID(),"expectedVersion",version(invoice),"motive","01","reason","Prueba"))
            .andExpect(status().isUnprocessableEntity());
        postJson(BASE+"/invoices/"+id+"/cancel",a,Map.of("operationId",UUID.randomUUID(),"expectedVersion",version(invoice),"motive","02","reason","Cancelación de prueba"))
            .andExpect(status().isAccepted());worker.processOne();invoice=getInvoice(a,id);
        assertThat(invoice.path("invoice").path("state").asText()).isEqualTo("TEST_CANCELLED");assertThat(invoice.path("invoice").path("uuid").isNull()).isTrue();
        postJson(BASE+"/invoices/"+id+"/status",a,command(invoice)).andExpect(status().isAccepted());worker.processOne();
        assertThat(getInvoice(a,id).path("invoice").path("state").asText()).isEqualTo("TEST_CANCELLED");
        JsonNode old=getInvoice(a,id);
        String sale=old.path("invoice").path("saleId").asText(),client=old.path("invoice").path("clientId").asText(),item=old.path("snapshot").path("concepts").get(0).path("saleItemId").asText();
        postJson(BASE+"/invoices",a,draft(sale,client,item,"100")).andExpect(status().isCreated());
        gateway.fault="TIMEOUT";postJson(BASE+"/invoices/"+id+"/status",a,command(old)).andExpect(status().isAccepted());worker.processOne();
        assertThat(getInvoice(a,id).path("invoice").path("state").asText()).isEqualTo("TEST_CANCELLED");
        mvc.perform(get(BASE+"/context")).andExpect(status().isUnauthorized());
    }
    @Test
    void uncertainResultMustBeReconciledWithoutSendingAnotherStamp()throws Exception{
        Staff a=staff(false);JsonNode invoice=prepare(a);String id=invoice.path("invoice").path("id").asText();gateway.fault="TIMEOUT";
        postJson(BASE+"/invoices/"+id+"/stamp",a,command(invoice)).andExpect(status().isAccepted());worker.processOne();invoice=getInvoice(a,id);
        assertThat(invoice.path("invoice").path("state").asText()).isEqualTo("UNKNOWN");
        assertThat(invoice.path("operations").get(1).path("code").asText()).isEqualTo("PAC_TIMEOUT");
        postJson(BASE+"/invoices/"+id+"/stamp",a,command(invoice)).andExpect(status().isConflict());assertThat(gateway.calls).isEqualTo(1);
        postJson(BASE+"/invoices/"+id+"/status",a,command(invoice)).andExpect(status().isAccepted());worker.processOne();
        assertThat(getInvoice(a,id).path("invoice").path("state").asText()).isEqualTo("TEST_VALIDATED");assertThat(gateway.keys).containsOnly(gateway.keys.getFirst());
    }
    @Test
    void definitiveRejectionCanRetryButUnsafeErrorsAndXmlStaySanitized()throws Exception{
        Staff a=staff(false);JsonNode invoice=prepare(a);String id=invoice.path("invoice").path("id").asText();gateway.fault="REJECT";
        postJson(BASE+"/invoices/"+id+"/stamp",a,command(invoice)).andExpect(status().isAccepted());worker.processOne();invoice=getInvoice(a,id);
        assertThat(invoice.path("invoice").path("state").asText()).isEqualTo("REJECTED");
        gateway.fault="XML";postJson(BASE+"/invoices/"+id+"/stamp",a,command(invoice)).andExpect(status().isAccepted());worker.processOne();invoice=getInvoice(a,id);
        assertThat(invoice.path("invoice").path("state").asText()).isEqualTo("UNKNOWN");assertThat(invoice.path("documents").isEmpty()).isTrue();assertThat(invoice.toString()).doesNotContain("file:///private");
        JsonNode local=prepare(a);String localId=local.path("invoice").path("id").asText();
        postJson(BASE+"/invoices/"+localId+"/void",a,command(local)).andExpect(status().isOk());local=getInvoice(a,localId);
        postJson(BASE+"/invoices/"+localId+"/status",a,command(local)).andExpect(status().isConflict());
        JsonNode other=prepare(a);String second=other.path("invoice").path("id").asText();gateway.fault="UNSAFE";
        postJson(BASE+"/invoices/"+second+"/stamp",a,command(other)).andExpect(status().isAccepted());worker.processOne();
        assertThat(getInvoice(a,second).toString()).doesNotContain("secret-must-never-be-stored").contains("PAC_UNEXPECTED_ERROR");
    }
    @Test
    void validatesCatalogCompatibilityTotalsAndPreservesReceiverSnapshot()throws Exception{
        Staff a=staff(false);JsonNode invoice=prepare(a);String id=invoice.path("invoice").path("id").asText();String client=invoice.path("invoice").path("clientId").asText();String owner=invoice.path("snapshot").path("client").path("ownerId").asText();
        putJson(BASE+"/clients/"+client,a,Map.of("ownerId",owner,"fiscal",fiscal("AAAA010101AAA","Nombre corregido","605"),"usage","G03","active",true,"expectedVersion",0,"reason","Corrección"))
            .andExpect(status().isUnprocessableEntity());
        putJson(BASE+"/clients/"+client,a,Map.of("ownerId",owner,"fiscal",fiscal("AAAA010101AAA","Nombre corregido","612"),"usage","G03","active",true,"expectedVersion",0,"reason","Corrección"))
            .andExpect(status().isOk());
        assertThat(getInvoice(a,id).path("snapshot").path("client").path("fiscal").path("name").asText()).isEqualTo("Receptor ficticio de pruebas");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM fiscal_evento WHERE recurso='CLIENT' AND recurso_id=?",Integer.class,client)).isEqualTo(2);
        mvc.perform(get(BASE+"/context").header(HttpHeaders.AUTHORIZATION,a.bearer())).andExpect(status().isOk()).andExpect(jsonPath("$.catalogs.release").value("SAT-CFDI-4.0-20261029"));
        String sale=invoice.path("invoice").path("saleId").asText(),item=invoice.path("snapshot").path("concepts").get(0).path("saleItemId").asText();
        postJson(BASE+"/invoices",a,draft(sale,client,item,"99")).andExpect(status().isUnprocessableEntity());
    }
    @Test
    void expiredWorkerLeaseAndProductionConfigurationNeverFakeAStamp()throws Exception{
        Staff a=staff(false);JsonNode invoice=prepare(a);String id=invoice.path("invoice").path("id").asText();Map<String,Object> command=command(invoice);
        postJson(BASE+"/invoices/"+id+"/stamp",a,command).andExpect(status().isAccepted());
        db.update("UPDATE fiscal_operacion SET estado='RUNNING',iniciada_en=DATE_SUB(UTC_TIMESTAMP(6),INTERVAL 11 MINUTE) WHERE id=?",command.get("operationId").toString());
        worker.processOne();invoice=getInvoice(a,id);assertThat(invoice.path("invoice").path("state").asText()).isEqualTo("UNKNOWN");assertThat(gateway.calls).isZero();
        gateway.disabled=true;JsonNode other=prepare(a);String otherId=other.path("invoice").path("id").asText();
        postJson(BASE+"/invoices/"+otherId+"/stamp",a,command(other)).andExpect(status().isServiceUnavailable());assertThat(gateway.calls).isZero();assertThat(other.path("invoice").path("uuid").isNull()).isTrue();
        gateway.disabled=false;gateway.notReady=true;JsonNode unverified=prepare(a);
        postJson(BASE+"/invoices/"+unverified.path("invoice").path("id").asText()+"/stamp",a,command(unverified)).andExpect(status().isServiceUnavailable());assertThat(gateway.calls).isZero();
    }
    @Test
    void concurrentRequestsProduceOnlyOneExternalOperation()throws Exception{
        Staff a=staff(false),b=staff(false);JsonNode invoice=prepare(a);String id=invoice.path("invoice").path("id").asText();var barrier=new CyclicBarrier(2);
        try(var executor=Executors.newFixedThreadPool(2)){
            var left=executor.submit(()->{barrier.await(10,TimeUnit.SECONDS);return postJson(BASE+"/invoices/"+id+"/stamp",a,command(invoice)).andReturn().getResponse().getStatus();});
            var right=executor.submit(()->{barrier.await(10,TimeUnit.SECONDS);return postJson(BASE+"/invoices/"+id+"/stamp",b,command(invoice)).andReturn().getResponse().getStatus();});
            assertThat(List.of(left.get(30,TimeUnit.SECONDS),right.get(30,TimeUnit.SECONDS))).containsExactlyInAnyOrder(202,409);
        }
        assertThat(db.queryForObject("SELECT COUNT(*) FROM fiscal_operacion WHERE comprobante_id=? AND tipo='STAMP'",Integer.class,id)).isEqualTo(1);
        worker.processOne();assertThat(gateway.calls).isEqualTo(1);
    }
    private Map<String,Object> fiscal(String rfc,String name,String regime){return Map.of("rfc",rfc,"name",name,"postalCode","01000","regime",regime);}
    @Test
    void missingSaleCannotCreateInvoiceOrFiscalOperation()throws Exception{
        Staff a=staff(false);JsonNode invoice=prepare(a);int invoices=db.queryForObject("SELECT COUNT(*) FROM comprobante_fiscal",Integer.class),operations=db.queryForObject("SELECT COUNT(*) FROM fiscal_operacion",Integer.class);
        postJson(BASE+"/invoices",a,draft("9223372036854775807",invoice.path("invoice").path("clientId").asText(),"1","100")).andExpect(status().isNotFound());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM comprobante_fiscal",Integer.class)).isEqualTo(invoices);assertThat(db.queryForObject("SELECT COUNT(*) FROM fiscal_operacion",Integer.class)).isEqualTo(operations);
    }
    private JsonNode prepare(Staff a)throws Exception{
        JsonNode context=body(mvc.perform(get(BASE+"/context").header(HttpHeaders.AUTHORIZATION,a.bearer())).andExpect(status().isOk()).andReturn());
        long version=context.path("issuer").isNull()?0:context.path("issuer").path("version").asLong();
        putJson(BASE+"/issuer",a,Map.of("fiscal",fiscal("AAA010101AAA","Emisor ficticio de pruebas","601"),"expectedVersion",version,"reason","Configuración ficticia"))
            .andExpect(status().isOk());
        String owner=body(postJson("/api/v1/owners",a,Map.of("firstName","Cliente ficticio","lastName",UUID.randomUUID().toString())).andExpect(status().isCreated()).andReturn()).path("id").asText();
        String client=body(postJson(BASE+"/clients",a,Map.of("ownerId",owner,"fiscal",fiscal("AAAA010101AAA","Receptor ficticio de pruebas","612"),"usage","G03","active",true,"expectedVersion",0,"reason","Datos ficticios"))
            .andExpect(status().isOk()).andReturn()).path("id").asText();
        String service=body(postJson("/api/v1/sales/services",a,Map.of("code","B-"+UUID.randomUUID().toString().toUpperCase(java.util.Locale.ROOT),"name","Concepto ficticio","price","100","active",true,"expectedVersion",0,"reason","Prueba"))
            .andExpect(status().isOk()).andReturn()).path("id").asText();
        JsonNode sale=body(postJson("/api/v1/sales",a,Map.of("operationId",UUID.randomUUID(),"ownerId",owner,"expectedVersion",0,"reason","Venta ficticia","items",List.of(Map.of("kind","SERVICE","catalogId",service,"quantity","1","discount","0"))))
            .andExpect(status().isCreated()).andReturn());
        String saleId=sale.path("sale").path("id").asText();
        String session=db.queryForList("SELECT id FROM turno_caja WHERE usuario_id=? AND estado='OPEN'",Long.class,a.id()).stream().findFirst().map(Object::toString).orElse(null);
        if(session==null){
            String register=body(postJson("/api/v1/cash/registers",a,Map.of("name","Caja fiscal de prueba "+UUID.randomUUID(),"active",true,"expectedVersion",0,"reason","Prueba"))
                .andExpect(status().isOk()).andReturn()).path("id").asText();
            session=body(postJson("/api/v1/cash/sessions",a,Map.of("operationId",UUID.randomUUID(),"registerId",register,"opening","0")).andExpect(status().isOk()).andReturn()).path("session").path("id").asText();
        }
        long cash=db.queryForObject("SELECT id FROM metodo_pago WHERE codigo='CASH'",Long.class);
        postJson("/api/v1/sales/"+saleId+"/checkout",a,Map.of("operationId",UUID.randomUUID(),"expectedVersion",0,"sessionId",session,"payments",List.of(Map.of("methodId",cash,"amount","100","tendered","100"))))
            .andExpect(status().isOk());
        return body(postJson(BASE+"/invoices",a,draft(saleId,client,sale.path("items").get(0).path("id").asText(),"100")).andExpect(status().isCreated()).andReturn());
    }
    private Map<String,Object> draft(String sale,String client,String item,String unit){return Map.of("operationId",UUID.randomUUID(),"saleId",sale,"clientId",client,"paymentForm","01","reviewed",true,"reason","Preparación de prueba","concepts",List.of(Map.of("saleItemId",item,"productServiceKey","01010101","unitKey","E48","taxObject","01","unitValue",unit,"discount","0","taxes",List.of())));}
    private long version(JsonNode invoice){return invoice.path("invoice").path("version").asLong();}
    private Map<String,Object> command(JsonNode invoice){return Map.of("operationId",UUID.randomUUID(),"expectedVersion",version(invoice),"reason","Solicitud de prueba explícita");}
    private JsonNode getInvoice(Staff a,String id)throws Exception{return body(mvc.perform(get(BASE+"/invoices/"+id).header(HttpHeaders.AUTHORIZATION,a.bearer())).andExpect(status().isOk()).andReturn());}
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
        if(!doctor)db.update("INSERT IGNORE INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo='RECEPTIONIST'",id);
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

