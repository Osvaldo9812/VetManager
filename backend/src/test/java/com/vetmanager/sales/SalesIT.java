package com.vetmanager.sales;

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
class SalesIT {
    private static final String BASE="/api/v1/sales";
    @Container private static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("sales_it").withUsername("lab_it").withPassword(UUID.randomUUID().toString());
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry){
        com.vetmanager.testing.IsolatedDatabase.configure(registry,MYSQL);
        byte[] key=new SecureRandom().generateSeed(32);
        registry.add("VET_DB_URL",MYSQL::getJdbcUrl);registry.add("VET_DB_USER",MYSQL::getUsername);
        registry.add("VET_DB_PASSWORD",MYSQL::getPassword);registry.add("VET_JWT_KEY",()->Base64.getEncoder().encodeToString(key));
        registry.add("vet.agenda.zone",()->"America/Mexico_City");
    }
    @Autowired com.vetmanager.cash.CashService cashService;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired UserAccountRepository accounts;
    @Autowired PasswordEncoder passwords;
    record Staff(long id,long vet,String bearer){}


    @Test
    void splitPaymentAndRefundPreserveMoneyInventoryAndCashDifferences()throws Exception{
        Staff a=staff(false);String product=product(a,"2","10.25");JsonNode session=open(a,"100");
        JsonNode sale=sale(a,product,"2","0.50");String id=sale.path("sale").path("id").asText();
        assertThat(stock(product)).isEqualByComparingTo("2");
        String cash=method("CASH"),card=method("CARD");
        var checkout=checkout(sale,session,List.of(Map.of("methodId",cash,"amount","10","tendered","20"),Map.of("methodId",card,"amount","10","reference","AUTH-TEST")));
        sale=body(postJson(BASE+"/"+id+"/checkout",a,checkout).andExpect(status().isOk()).andExpect(jsonPath("$.sale.state").value("PAID")).andExpect(jsonPath("$.payments[0].change").value("10.00")).andReturn());
        postJson(BASE+"/"+id+"/checkout",a,checkout).andExpect(status().isOk());
        assertThat(stock(product)).isEqualByComparingTo("0");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM pago WHERE venta_id=?",Integer.class,id)).isEqualTo(2);
        assertThat(expected(session)).isEqualByComparingTo("110");
        JsonNode allocation=sale.path("allocations").get(0);
        var refund=refund(sale,session,List.of(Map.of("allocationId",allocation.path("id").asText(),"received","1","restock","1","fit",true)));
        sale=body(postJson(BASE+"/"+id+"/refund",a,refund).andExpect(status().isOk()).andExpect(jsonPath("$.sale.state").value("REFUNDED")).andReturn());
        postJson(BASE+"/"+id+"/refund",a,refund).andExpect(status().isOk());
        assertThat(stock(product)).isEqualByComparingTo("1");assertThat(expected(session)).isEqualByComparingTo("100");
        postJson(BASE+"/"+id+"/refund",a,refund(sale,session,List.of())).andExpect(status().isConflict());
        String sid=session.path("session").path("id").asText();JsonNode cut=cut(a,sid);
        postJson("/api/v1/cash/sessions/"+sid+"/close",a,Map.of("operationId",UUID.randomUUID(),"expectedVersion",cut.path("session").path("version").asLong(),"counted","99"))
            .andExpect(status().isUnprocessableEntity());
        postJson("/api/v1/cash/sessions/"+sid+"/close",a,Map.of("operationId",UUID.randomUUID(),"expectedVersion",cut.path("session").path("version").asLong(),"counted","99","reason","Diferencia de prueba"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.session.difference").value("-1.00"));
        putJson(BASE+"/"+id,a,draft(product,"1","0")).andExpect(status().isConflict());
    }
    @Test
    void failedPaymentExpiredBatchAndInsufficientStockLeaveSalePending()throws Exception{
        Staff a=staff(false);String product=product(a,"1","5");JsonNode session=open(a,"0");
        JsonNode sale=sale(a,product,"2","0");String id=sale.path("sale").path("id").asText();
        postJson(BASE+"/"+id+"/checkout",a,checkout(sale,session,List.of(Map.of("methodId",method("CASH"),"amount","10","tendered","10")))).andExpect(status().isConflict());
        assertPending(id,product,"1");
        sale=sale(a,product,"1","0");id=sale.path("sale").path("id").asText();
        postJson(BASE+"/"+id+"/checkout",a,checkout(sale,session,List.of(Map.of("methodId",method("CASH"),"amount","4","tendered","4")))).andExpect(status().isUnprocessableEntity());
        assertPending(id,product,"1");
        db.update("UPDATE lote SET caduca_en=? WHERE producto_id=?",java.time.LocalDate.now(java.time.ZoneId.of("America/Mexico_City")).minusDays(1),product);
        postJson(BASE+"/"+id+"/checkout",a,checkout(sale,session,List.of(Map.of("methodId",method("CASH"),"amount","5","tendered","5")))).andExpect(status().isConflict());
        assertPending(id,product,"1");
    }
    @Test
    void concurrentSalesOpeningAndClosingNeverDoubleChargeOrOversell()throws Exception{
        Staff a=staff(false),b=staff(false);String product=product(a,"1","1");JsonNode sa=open(a,"0"),sb=open(b,"0");
        JsonNode va=sale(a,product,"1","0"),vb=sale(b,product,"1","0");
        var barrier=new CyclicBarrier(2);String cash=method("CASH");
        try(var executor=Executors.newFixedThreadPool(2)){
            var left=executor.submit(()->{barrier.await(10,TimeUnit.SECONDS);return postJson(BASE+"/"+va.path("sale").path("id").asText()+"/checkout",a,checkout(va,sa,List.of(Map.of("methodId",cash,"amount","1","tendered","1")))).andReturn().getResponse().getStatus();});
            var right=executor.submit(()->{barrier.await(10,TimeUnit.SECONDS);return postJson(BASE+"/"+vb.path("sale").path("id").asText()+"/checkout",b,checkout(vb,sb,List.of(Map.of("methodId",cash,"amount","1","tendered","1")))).andReturn().getResponse().getStatus();});
            assertThat(List.of(left.get(30,TimeUnit.SECONDS),right.get(30,TimeUnit.SECONDS))).containsExactlyInAnyOrder(200,409);
        }
        assertThat(stock(product)).isEqualByComparingTo("0");
        postJson("/api/v1/cash/sessions",a,Map.of("operationId",UUID.randomUUID(),"registerId",sa.path("session").path("registerId").asText(),"opening","0")).andExpect(status().isConflict());
        postJson("/api/v1/cash/sessions/"+sa.path("session").path("id").asText()+"/close",b,Map.of("operationId",UUID.randomUUID(),"expectedVersion",0,"counted","0"))
            .andExpect(status().isForbidden());
        JsonNode zero=sale(a,product,"1","0");
        postJson(BASE+"/"+zero.path("sale").path("id").asText()+"/checkout",a,checkout(zero,sb,List.of(Map.of("methodId",cash,"amount","1","tendered","1")))).andExpect(status().isForbidden());
    }
    @Test
    void servicesAuthorizationManualCashAndClosedSessions()throws Exception{
        Staff cashier=staff(false),reception=staff(true);
        JsonNode service=body(postJson(BASE+"/services",cashier,Map.of("code","S-"+UUID.randomUUID().toString().toUpperCase(java.util.Locale.ROOT),"name","Servicio ficticio","price","12.50","active",true,"expectedVersion",0,"reason","Alta"))
            .andExpect(status().isOk()).andReturn());
        var draft=new java.util.HashMap<String,Object>(Map.of("operationId",UUID.randomUUID(),"expectedVersion",0,"reason","Servicio de prueba","items",List.of(Map.of("kind","SERVICE","catalogId",service.path("id").asText(),"quantity","1","discount","0"))));
        JsonNode sale=body(postJson(BASE,reception,draft).andExpect(status().isCreated()).andReturn());String id=sale.path("sale").path("id").asText();
        JsonNode session=open(cashier,"20");String sid=session.path("session").path("id").asText();
        postJson(BASE+"/"+id+"/checkout",reception,checkout(sale,session,List.of(Map.of("methodId",method("CARD"),"amount","12.50","reference","TEST")))).andExpect(status().isForbidden());
        sale=body(postJson(BASE+"/"+id+"/checkout",cashier,checkout(sale,session,List.of(Map.of("methodId",method("CARD"),"amount","12.50","reference","TEST")))).andExpect(status().isOk()).andReturn());
        postJson("/api/v1/cash/sessions/"+sid+"/close",cashier,Map.of("operationId",UUID.randomUUID(),"expectedVersion",0,"counted","20")).andExpect(status().isConflict());
        JsonNode cut=cut(cashier,sid);
        cut=body(postJson("/api/v1/cash/sessions/"+sid+"/movements",cashier,Map.of("operationId",UUID.randomUUID(),"expectedVersion",cut.path("session").path("version").asLong(),"direction","WITHDRAW","amount","5","reason","Retiro documentado"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.expectedCash").value("15.00")).andReturn());
        postJson("/api/v1/cash/sessions/"+sid+"/close",cashier,Map.of("operationId",UUID.randomUUID(),"expectedVersion",cut.path("session").path("version").asLong(),"counted","15"))
            .andExpect(status().isOk());
        postJson(BASE+"/"+id+"/refund",cashier,refund(sale,session,List.of())).andExpect(status().isConflict());
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        draft.put("operationId",UUID.randomUUID());draft.put("items",List.of(Map.of("kind","SERVICE","catalogId",service.path("id").asText(),"quantity","1","discount","1","discountReason","No autorizado")));
        postJson(BASE,reception,draft).andExpect(status().isForbidden());
    }
    @Test
    void closeRacingCheckoutCannotAcceptALatePayment()throws Exception{
        Staff a=staff(false);String product=product(a,"1","1");JsonNode session=open(a,"0"),sale=sale(a,product,"1","0");
        String sid=session.path("session").path("id").asText(),id=sale.path("sale").path("id").asText();
        var barrier=new CyclicBarrier(2);
        try(var executor=Executors.newFixedThreadPool(2)){
            var pay=executor.submit(()->{barrier.await(10,TimeUnit.SECONDS);return postJson(BASE+"/"+id+"/checkout",a,checkout(sale,session,List.of(Map.of("methodId",method("CASH"),"amount","1","tendered","1")))).andReturn().getResponse().getStatus();});
            var close=executor.submit(()->{barrier.await(10,TimeUnit.SECONDS);return postJson("/api/v1/cash/sessions/"+sid+"/close",a,Map.of("operationId",UUID.randomUUID(),"expectedVersion",0,"counted","0")).andReturn().getResponse().getStatus();});
            assertThat(List.of(pay.get(30,TimeUnit.SECONDS),close.get(30,TimeUnit.SECONDS))).containsExactlyInAnyOrder(200,409);
        }
        String state=db.queryForObject("SELECT estado FROM turno_caja WHERE id=?",String.class,sid);
        if(state.equals("CLOSED")){assertPending(id,product,"1");}
        else{assertThat(db.queryForObject("SELECT estado FROM venta WHERE id=?",String.class,id)).isEqualTo("PAID");assertThat(stock(product)).isEqualByComparingTo("0");}
    }
    @Test
    void expiredPhysicalReturnRollsBackRefundButFinancialOnlyReturnIsAllowed()throws Exception{
        Staff a=staff(false);String product=product(a,"1","5");JsonNode session=open(a,"0"),sale=sale(a,product,"1","0");String id=sale.path("sale").path("id").asText();
        sale=body(postJson(BASE+"/"+id+"/checkout",a,checkout(sale,session,List.of(Map.of("methodId",method("CASH"),"amount","5","tendered","5")))).andExpect(status().isOk()).andReturn());
        db.update("UPDATE lote SET caduca_en=? WHERE producto_id=?",java.time.LocalDate.now(java.time.ZoneId.of("America/Mexico_City")).minusDays(1),product);
        postJson(BASE+"/"+id+"/refund",a,refund(sale,session,List.of(Map.of("allocationId",sale.path("allocations").get(0).path("id").asText(),"received","1","restock","1","fit",true)))).andExpect(status().isConflict());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM reembolso WHERE venta_id=?",Integer.class,id)).isZero();
        assertThat(db.queryForObject("SELECT estado FROM venta WHERE id=?",String.class,id)).isEqualTo("PAID");
        postJson(BASE+"/"+id+"/refund",a,refund(sale,session,List.of())).andExpect(status().isOk());assertThat(stock(product)).isEqualByComparingTo("0");
    }
    @Test
    void reportQueriesExportsAndBranchAuthorization()throws Exception{
        Staff admin=staff(false),reader=staff(true);String today=java.time.LocalDate.now(java.time.ZoneId.of("America/Mexico_City")).toString();
        String query="?from="+today+"&to="+today+"&branchId=1";
        for(var type:com.vetmanager.reports.ReportType.values())mvc.perform(get("/api/v1/reports/"+type+query).header(HttpHeaders.AUTHORIZATION,admin.bearer())).andExpect(status().isOk()).andExpect(jsonPath("$.type").value(type.name()));
        mvc.perform(get("/api/v1/reports/SALES"+query).header(HttpHeaders.AUTHORIZATION,reader.bearer())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/reports/PATIENTS/xlsx"+query).header(HttpHeaders.AUTHORIZATION,reader.bearer())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/reports/PATIENTS"+query+"&size=101").header(HttpHeaders.AUTHORIZATION,admin.bearer())).andExpect(status().isUnprocessableEntity());
        String branch=body(postJson("/api/v1/branches",admin,Map.of("code","B"+UUID.randomUUID().toString().replace("-","").toUpperCase(),"name","Sucursal de prueba","active",true,"expectedVersion",0,"reason","Prueba multisedes")).andExpect(status().isOk()).andReturn()).path("id").asText();
        mvc.perform(get("/api/v1/reports/PATIENTS?from="+today+"&to="+today+"&branchId="+branch).header(HttpHeaders.AUTHORIZATION,reader.bearer())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/inventory/context").header(HttpHeaders.AUTHORIZATION,reader.bearer()).header("X-Branch-Id",branch)).andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/branches/"+branch+"/users/"+reader.id()).header(HttpHeaders.AUTHORIZATION,admin.bearer()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("allowed",true,"reason","Acceso de prueba")))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/reports/PATIENTS?from="+today+"&to="+today+"&branchId="+branch).header(HttpHeaders.AUTHORIZATION,reader.bearer())).andExpect(status().isOk());
        db.update("UPDATE sucursal SET activo=FALSE WHERE id=?",branch);
        mvc.perform(get("/api/v1/reports/PATIENTS?from="+today+"&to="+today+"&branchId="+branch).header(HttpHeaders.AUTHORIZATION,reader.bearer()).header("X-Branch-Id",branch)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/inventory/context").header(HttpHeaders.AUTHORIZATION,admin.bearer()).header("X-Branch-Id",branch)).andExpect(status().isForbidden());
        byte[] excel=mvc.perform(get("/api/v1/reports/SALES/xlsx"+query).header(HttpHeaders.AUTHORIZATION,admin.bearer())).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try(var zip=new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(excel))){var entries=new java.util.ArrayList<String>();java.util.zip.ZipEntry entry;while((entry=zip.getNextEntry())!=null)entries.add(entry.getName());assertThat(entries).contains("xl/worksheets/sheet1.xml","xl/workbook.xml");}
        byte[] pdf=mvc.perform(get("/api/v1/reports/SALES/pdf"+query).header(HttpHeaders.AUTHORIZATION,admin.bearer())).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try(var doc=org.apache.pdfbox.Loader.loadPDF(pdf)){assertThat(new org.apache.pdfbox.text.PDFTextStripper().getText(doc)).contains(today,"VetManager");}
    }
    @Test
    void separateBranchStockAndExpenseReversalsAreAudited()throws Exception{
        Staff admin=staff(false);String product=product(admin,"2","10");
        String branch=body(postJson("/api/v1/branches",admin,Map.of("code","B"+UUID.randomUUID().toString().replace("-","").toUpperCase(),"name","Otra sede","active",true,"expectedVersion",0,"reason","Prueba de saldo")).andExpect(status().isOk()).andReturn()).path("id").asText();
        mvc.perform(get("/api/v1/inventory/products/"+product).header(HttpHeaders.AUTHORIZATION,admin.bearer()).header("X-Branch-Id",branch)).andExpect(status().isOk()).andExpect(jsonPath("$.product.total").value("0.000000"));
        long lot=db.queryForObject("SELECT id FROM lote WHERE producto_id=?",Long.class,product);
        var entry=Map.of("operationId",UUID.randomUUID(),"productId",product,"batchId",lot,"quantity","5","reason","Entrada en otra sede");
        mvc.perform(post("/api/v1/inventory/entries").header(HttpHeaders.AUTHORIZATION,admin.bearer()).header("X-Branch-Id",branch).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(entry))).andExpect(status().isOk());
        assertThat(db.queryForObject("SELECT cantidad FROM existencia WHERE lote_id=? AND sucursal_id=1",java.math.BigDecimal.class,lot)).isEqualByComparingTo("2");
        assertThat(db.queryForObject("SELECT cantidad FROM existencia WHERE lote_id=? AND sucursal_id=?",java.math.BigDecimal.class,lot,branch)).isEqualByComparingTo("5");
        String today=java.time.LocalDate.now(java.time.ZoneId.of("America/Mexico_City")).toString();
        var expense=Map.of("operationId",UUID.randomUUID(),"date",today,"category","Servicios","concept","Prueba documental","amount","12.50","reference","TEST");
        String id=body(postJson("/api/v1/reports/expenses",admin,expense).andExpect(status().isOk()).andReturn()).path("id").asText();
        postJson("/api/v1/reports/expenses",admin,expense).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        var reverse=Map.of("operationId",UUID.randomUUID(),"reason","Corrección documentada");
        postJson("/api/v1/reports/expenses/"+id+"/reverse",admin,reverse).andExpect(status().isOk());
        postJson("/api/v1/reports/expenses/"+id+"/reverse",admin,reverse).andExpect(status().isOk());
        assertThat(db.queryForObject("SELECT SUM(importe) FROM gasto_administrativo WHERE id=? OR original_id=?",java.math.BigDecimal.class,id,id)).isEqualByComparingTo("0");
    }
    @Test
    void salesAndIncomeDoNotDoubleCountSplitPaymentsAndUseLocalDayBoundaries()throws Exception{
        Staff a=staff(false);String product=product(a,"2","10");JsonNode session=open(a,"50"),sale=sale(a,product,"1","0");String id=sale.path("sale").path("id").asText();
        postJson(BASE+"/"+id+"/checkout",a,checkout(sale,session,List.of(Map.of("methodId",method("CASH"),"amount","6","tendered","6"),Map.of("methodId",method("CARD"),"amount","4","reference","TEST")))).andExpect(status().isOk());
        String branch=body(postJson("/api/v1/branches",a,Map.of("code","B"+UUID.randomUUID().toString().replace("-","").toUpperCase(),"name","Finanzas de prueba","active",true,"expectedVersion",0,"reason","Aislar periodo")).andExpect(status().isOk()).andReturn()).path("id").asText();
        // Attribute fixture to an isolated branch; 05:59 UTC is the previous Mexico City day.
        db.update("UPDATE venta SET sucursal_id=?,confirmado_en='2026-01-02 05:59:59' WHERE id=?",branch,id);
        String registerName="Caja fixture "+UUID.randomUUID();db.update("INSERT INTO caja(nombre,activo,sucursal_id,creado_por) VALUES (?,TRUE,?,?)",registerName,branch,a.id());long register=db.queryForObject("SELECT id FROM caja WHERE nombre=?",Long.class,registerName);
        db.update("UPDATE turno_caja SET caja_id=?,sucursal_id=? WHERE id=?",register,branch,session.path("session").path("id").asText());
        db.update("UPDATE pago SET creado_en='2026-01-02 05:59:59' WHERE venta_id=?",id);
        var salesReport=body(mvc.perform(get("/api/v1/reports/SALES?from=2026-01-01&to=2026-01-01&branchId="+branch).header(HttpHeaders.AUTHORIZATION,a.bearer())).andExpect(status().isOk()).andReturn());
        assertThat(salesReport.path("rows").size()).isEqualTo(1);assertThat(salesReport.path("rows").get(0).path("quantity").asText()).isEqualTo("1");assertThat(salesReport.path("rows").get(0).path("amount").asText()).isEqualTo("10.00");
        var income=body(mvc.perform(get("/api/v1/reports/INCOME?from=2026-01-01&to=2026-01-01&branchId="+branch).header(HttpHeaders.AUTHORIZATION,a.bearer())).andExpect(status().isOk()).andReturn());
        assertThat(income.path("rows").size()).isEqualTo(2);assertThat(income.path("totals").toString()).contains("10.00");
        mvc.perform(get("/api/v1/reports/SALES?from=2026-01-02&to=2026-01-02&branchId="+branch).header(HttpHeaders.AUTHORIZATION,a.bearer())).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
    }
    @Test
    void cashCloseReplaysOriginalKeyButCannotCloseTwice()throws Exception{
        Staff a=staff(false);JsonNode session=open(a,"0");String id=session.path("session").path("id").asText();
        String code="FK"+UUID.randomUUID().toString().replace("-","");db.update("INSERT INTO sucursal(codigo,nombre) VALUES (?,'Sucursal FK de prueba')",code);long other=db.queryForObject("SELECT id FROM sucursal WHERE codigo=?",Long.class,code);
        org.assertj.core.api.Assertions.assertThatThrownBy(()->db.update("UPDATE turno_caja SET sucursal_id=? WHERE id=?",other,id)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        var close=Map.of("operationId",UUID.randomUUID(),"expectedVersion",session.path("session").path("version").asLong(),"counted","0");
        postJson("/api/v1/cash/sessions/"+id+"/close",a,close).andExpect(status().isOk());postJson("/api/v1/cash/sessions/"+id+"/close",a,close).andExpect(status().isOk());
        postJson("/api/v1/cash/sessions/"+id+"/close",a,Map.of("operationId",UUID.randomUUID(),"expectedVersion",1,"counted","0")).andExpect(status().isConflict());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM pos_operacion WHERE tipo='CASH_CLOSE' AND recurso_id=?",Integer.class,id)).isEqualTo(1);
    }
    @Test
    void branchDeactivationCannotRaceWithAnAuthorizedCashOpening()throws Exception{
        Staff a=staff(false);String code="B"+UUID.randomUUID().toString().replace("-","").toUpperCase();
        String branch=body(postJson("/api/v1/branches",a,Map.of("code",code,"name","Sucursal de concurrencia","active",true,"expectedVersion",0,"reason","Prueba de carrera")).andExpect(status().isOk()).andReturn()).path("id").asText();
        String register=body(mvc.perform(post("/api/v1/cash/registers").header(HttpHeaders.AUTHORIZATION,a.bearer()).header("X-Branch-Id",branch).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("name","Caja "+UUID.randomUUID(),"active",true,"expectedVersion",0,"reason","Prueba")))).andExpect(status().isOk()).andReturn()).path("id").asText();
        var locked=new CountDownLatch(1);var started=new CountDownLatch(1);var release=new CountDownLatch(1);
        try(var executor=Executors.newFixedThreadPool(2)){
            var disable=executor.submit(()->new org.springframework.transaction.support.TransactionTemplate(transactionManager).execute(s->{db.queryForObject("SELECT id FROM sucursal WHERE id=? FOR UPDATE",Long.class,branch);locked.countDown();try{if(!release.await(10,TimeUnit.SECONDS))throw new IllegalStateException("Latch timeout");}catch(InterruptedException e){throw new IllegalStateException(e);}db.update("UPDATE sucursal SET activo=FALSE WHERE id=?",branch);return true;}));
            assertThat(locked.await(10,TimeUnit.SECONDS)).isTrue();
            var opening=executor.submit(()->{com.vetmanager.branches.BranchScope.set(Long.parseLong(branch));started.countDown();try{cashService.open(a.id(),new com.vetmanager.cash.CashDtos.Open(UUID.randomUUID(),Long.parseLong(register),java.math.BigDecimal.ZERO));return "OPENED";}catch(com.vetmanager.common.validation.BusinessRuleException e){return e.code();}finally{com.vetmanager.branches.BranchScope.clear();}});
            assertThat(started.await(10,TimeUnit.SECONDS)).isTrue();release.countDown();assertThat(disable.get(20,TimeUnit.SECONDS)).isTrue();assertThat(opening.get(20,TimeUnit.SECONDS)).isEqualTo("SUCURSAL_INACTIVA");
        }finally{release.countDown();}
        assertThat(db.queryForObject("SELECT COUNT(*) FROM turno_caja WHERE sucursal_id=?",Integer.class,branch)).isZero();
    }
    @Test
    void failureAfterFirstProductWithdrawalRollsBackTheEntireCheckout()throws Exception{
        Staff a=staff(false);String first=product(a,"2","5"),second=product(a,"1","5");JsonNode session=open(a,"0");
        var draft=Map.of("operationId",UUID.randomUUID(),"expectedVersion",0,"reason","Rollback multílínea", "items",List.of(Map.of("kind","PRODUCT","catalogId",first,"quantity","1","discount","0"),Map.of("kind","PRODUCT","catalogId",second,"quantity","2","discount","0")));
        JsonNode sale=body(postJson(BASE,a,draft).andExpect(status().isCreated()).andReturn());String id=sale.path("sale").path("id").asText();
        postJson(BASE+"/"+id+"/checkout",a,checkout(sale,session,List.of(Map.of("methodId",method("CASH"),"amount","15","tendered","15")))).andExpect(status().isConflict());
        assertPending(id,first,"2");assertThat(stock(second)).isEqualByComparingTo("1");assertThat(expected(session)).isEqualByComparingTo("0");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM movimiento_stock WHERE tipo='SALE' AND producto_id IN (?,?)",Integer.class,first,second)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM pos_operacion WHERE recurso_id=? AND tipo='SALE_PAY'",Integer.class,id)).isZero();
    }
    private Map<String,Object> draft(String product,String quantity,String discount){return Map.of("operationId",UUID.randomUUID(),"expectedVersion",0,"reason","Captura ficticia","items",List.of(Map.of("kind","PRODUCT","catalogId",product,"quantity",quantity,"discount",discount,"discountReason","Descuento documentado")));}
    private JsonNode sale(Staff a,String p,String q,String d)throws Exception{return body(postJson(BASE,a,draft(p,q,d)).andExpect(status().isCreated()).andReturn());}
    private JsonNode open(Staff a,String opening)throws Exception{
        String register=body(postJson("/api/v1/cash/registers",a,Map.of("name","Caja "+UUID.randomUUID(),"active",true,"expectedVersion",0,"reason","Alta ficticia")).andExpect(status().isOk()).andReturn()).path("id").asText();
        return body(postJson("/api/v1/cash/sessions",a,Map.of("operationId",UUID.randomUUID(),"registerId",register,"opening",opening)).andExpect(status().isOk()).andReturn());
    }
    private String product(Staff a,String qty,String price)throws Exception{
        String p=body(postJson("/api/v1/inventory/products",a,Map.of("sku","V-"+UUID.randomUUID().toString().toUpperCase(java.util.Locale.ROOT),"name","Producto ficticio","unit","unidad","minimum","0","lotControlled",true,"active",true,"version",0,"reason","Alta"))
            .andExpect(status().isCreated()).andReturn()).path("id").asText();
        String lot=body(postJson("/api/v1/inventory/batches",a,Map.of("productId",p,"code",UUID.randomUUID(),"expiresAt",java.time.LocalDate.now().plusDays(50).toString())).andExpect(status().isCreated()).andReturn()).path("id").asText();
        postJson("/api/v1/inventory/entries",a,Map.of("operationId",UUID.randomUUID(),"productId",p,"batchId",lot,"quantity",qty,"reason","Entrada ficticia")).andExpect(status().isOk());
        putJson(BASE+"/products/"+p+"/price",a,Map.of("price",price,"expectedVersion",0,"reason","Tarifa ficticia")).andExpect(status().isOk());return p;
    }
    private String method(String code){return db.queryForObject("SELECT id FROM metodo_pago WHERE codigo=?",Long.class,code).toString();}
    private Map<String,Object> checkout(JsonNode sale,JsonNode session,List<Map<String,Object>> payments){return Map.of("operationId",UUID.randomUUID(),"expectedVersion",sale.path("sale").path("version").asLong(),"sessionId",session.path("session").path("id").asText(),"payments",payments);}
    private Map<String,Object> refund(JsonNode sale,JsonNode session,List<Map<String,Object>> returns){return Map.of("operationId",UUID.randomUUID(),"expectedVersion",sale.path("sale").path("version").asLong(),"sessionId",session.path("session").path("id").asText(),"reason","Reversa total documentada","returns",returns);}
    private JsonNode cut(Staff a,String sid)throws Exception{return body(mvc.perform(get("/api/v1/cash/sessions/"+sid).header(HttpHeaders.AUTHORIZATION,a.bearer())).andExpect(status().isOk()).andReturn());}
    private java.math.BigDecimal stock(String product){return db.queryForObject("SELECT COALESCE(SUM(e.cantidad),0) FROM existencia e JOIN lote l ON l.id=e.lote_id WHERE l.producto_id=?",java.math.BigDecimal.class,product);}
    private java.math.BigDecimal expected(JsonNode session){return db.queryForObject("SELECT COALESCE(SUM(m.importe),0) FROM movimiento_caja m JOIN metodo_pago p ON p.id=m.metodo_id WHERE m.turno_id=? AND p.efectivo=TRUE",java.math.BigDecimal.class,session.path("session").path("id").asText());}
    private void assertPending(String id,String product,String quantity){assertThat(db.queryForObject("SELECT estado FROM venta WHERE id=?",String.class,id)).isEqualTo("PENDING");assertThat(db.queryForObject("SELECT COUNT(*) FROM pago WHERE venta_id=?",Integer.class,id)).isZero();assertThat(stock(product)).isEqualByComparingTo(quantity);}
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

