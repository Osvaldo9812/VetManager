package com.vetmanager.testing;

import java.io.*;import java.net.ServerSocket;import java.nio.file.*;import java.security.SecureRandom;import java.util.*;import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.databind.ObjectMapper;import com.vetmanager.users.persistence.*;
import org.junit.jupiter.api.Test;import org.springframework.beans.factory.annotation.Autowired;import org.springframework.boot.test.context.SpringBootTest;import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.security.crypto.password.PasswordEncoder;import org.springframework.test.context.*;
import org.testcontainers.containers.MySQLContainer;import org.testcontainers.junit.jupiter.*;import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"server.address=127.0.0.1","springdoc.api-docs.enabled=false"})
@ActiveProfiles("mysql") @Testcontainers
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
class BrowserE2EIT {
 @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.4").withDatabaseName("vetmanager_browser_e2e").withUsername("browser_e2e").withPassword(UUID.randomUUID().toString());
 private static final int FRONT_PORT=freePort();
 @DynamicPropertySource static void properties(DynamicPropertyRegistry r){IsolatedDatabase.configure(r,MYSQL);byte[] key=new SecureRandom().generateSeed(32);r.add("VET_JWT_KEY",()->Base64.getEncoder().encodeToString(key));r.add("vet.agenda.zone",()->"America/Mexico_City");r.add("vet.auth.allowed-origins",()->"https://127.0.0.1:"+FRONT_PORT);}
 @LocalServerPort int port;@Autowired JdbcTemplate db;@Autowired UserAccountRepository accounts;@Autowired PasswordEncoder passwords;@Autowired ObjectMapper json;
 @Test void browserJourneysUseOnlyDisposableDatabaseAndLocalServer()throws Exception{
  Path backend=Path.of(System.getProperty("user.dir")).toAbsolutePath();Path frontend=backend.resolve("../frontend").normalize();
  assertThat(Files.exists(frontend.resolve("node_modules/@playwright/test/package.json"))).as("Install frontend development dependencies first").isTrue();
  assertThat(Files.exists(frontend.resolve("dist/vetmanager-frontend/browser/index.html"))).as("Build frontend first").isTrue();
  String run=UUID.randomUUID().toString();Path root=backend.resolve("target/e2e/"+run);Files.createDirectories(root);
  var users=new ArrayList<Map<String,Object>>();for(int i=0;i<16;i++){
   String login="e2e-"+run.substring(0,8)+"-"+i,password=UUID.randomUUID()+"!a9";accounts.saveAndFlush(new UserAccount(login,"Personal sintético "+i,passwords.encode(password)));
   long id=db.queryForObject("SELECT id FROM usuario WHERE login=?",Long.class,login);
   db.update("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT ?,id FROM rol WHERE codigo IN ("+(i==13?"'ASSISTANT'":"'ADMIN','VETERINARIAN','RECEPTIONIST','PHARMACIST','CASHIER'")+")",id);
   long vet=0;if(i!=13){db.update("INSERT INTO veterinario(usuario_id,activo) VALUES (?,TRUE)",id);vet=db.queryForObject("SELECT id FROM veterinario WHERE usuario_id=?",Long.class,id);}
   users.add(Map.of("login",login,"password",password,"id",Long.toString(id),"vetId",Long.toString(vet)));
  }
  Path bootstrap=root.resolve("bootstrap.json");json.writeValue(bootstrap.toFile(),Map.of("runId",run,"baseURL","https://127.0.0.1:"+FRONT_PORT,"accounts",users));
  Path certificate=root.resolve("localhost.p12");String pass=UUID.randomUUID().toString();String keytool=Path.of(System.getProperty("java.home"),"bin",isWindows()?"keytool.exe":"keytool").toString();
  Process cert=new ProcessBuilder(keytool,"-genkeypair","-alias","e2e","-keyalg","RSA","-keysize","2048","-dname","CN=localhost","-ext","SAN=IP:127.0.0.1,DNS:localhost","-validity","1","-storetype","PKCS12","-keystore",certificate.toString(),"-storepass",pass,"-noprompt").redirectErrorStream(true).redirectOutput(root.resolve("certificate.log").toFile()).start();
  assertThat(cert.waitFor(30,TimeUnit.SECONDS)&&cert.exitValue()==0).as("Create ephemeral local HTTPS certificate").isTrue();
  ProcessBuilder builder=new ProcessBuilder(isWindows()?List.of("cmd.exe","/c","npm.cmd","run","test:e2e"):List.of("npm","run","test:e2e"));builder.directory(frontend.toFile());
  var env=builder.environment();env.put("VET_E2E_BOOTSTRAP",bootstrap.toString());env.put("VET_E2E_BACKEND_URL","http://127.0.0.1:"+port);env.put("VET_E2E_PORT",Integer.toString(FRONT_PORT));env.put("VET_E2E_TLS_PFX",certificate.toString());env.put("VET_E2E_TLS_PASSWORD",pass);
  builder.redirectErrorStream(true).redirectOutput(backend.resolve("target/e2e-playwright.log").toFile());Process browser=builder.start();
  try{boolean done=browser.waitFor(12,TimeUnit.MINUTES);assertThat(done).as("E2E timeout: inspect target/e2e-playwright.log").isTrue();assertThat(browser.exitValue()).as("Playwright failed: target/e2e-playwright.log and frontend/test-results/e2e").isZero();}
  finally{if(browser.isAlive()){browser.descendants().forEach(ProcessHandle::destroy);browser.destroy();}Files.deleteIfExists(bootstrap);Files.deleteIfExists(certificate);}
 }
 private static boolean isWindows(){return System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");}
 private static int freePort(){try(var socket=new ServerSocket(0,1,java.net.InetAddress.getLoopbackAddress())){return socket.getLocalPort();}catch(IOException e){throw new IllegalStateException(e);}}
}
