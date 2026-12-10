package com.vetmanager.testing;
import org.springframework.test.context.DynamicPropertyRegistry;import org.testcontainers.containers.MySQLContainer;
/** Only URLs and credentials supplied by a running test container are used, including Flyway. */
public final class IsolatedDatabase {
 private IsolatedDatabase(){}
 public static void configure(DynamicPropertyRegistry registry,MySQLContainer<?> mysql){configure(registry,mysql,false);}
 public static void configure(DynamicPropertyRegistry registry,MySQLContainer<?> mysql,boolean fakeEmail){
  java.util.function.Supplier<Object> url=()->{if(!mysql.isRunning()||mysql.getContainerId()==null)throw new IllegalStateException("A running isolated MySQL test container is required");return mysql.getJdbcUrl();};
  registry.add("spring.datasource.url",url);registry.add("spring.datasource.username",mysql::getUsername);registry.add("spring.datasource.password",mysql::getPassword);
  registry.add("spring.flyway.url",url);registry.add("spring.flyway.user",mysql::getUsername);registry.add("spring.flyway.password",mysql::getPassword);
  registry.add("spring.flyway.clean-disabled",()->"true");registry.add("spring.flyway.baseline-on-migrate",()->"false");registry.add("spring.jpa.hibernate.ddl-auto",()->"validate");registry.add("spring.sql.init.mode",()->"never");
  registry.add("vet.fiscal.provider",()->"LOCAL_TEST");registry.add("vet.fiscal.worker-enabled",()->"false");registry.add("vet.notifications.worker-enabled",()->"false");registry.add("vet.notifications.external-enabled",()->Boolean.toString(fakeEmail));
  for(String key:new String[]{"smtp-host","smtp-user","smtp-password","smtp-from"})registry.add("vet.notifications."+key,()->"");
 }
}
