package com.vetmanager.config;
import java.nio.file.*;
import org.flywaydb.core.Flyway;
/** Explicit private one-shot task; never runs during ordinary backend startup. */
public final class ContainerMigration {
 private ContainerMigration(){}
 public static void main(String[] args)throws Exception{
  String url=System.getenv("VET_DB_URL"), user=System.getenv("VET_FLYWAY_USER");
  if(url==null||!url.startsWith("jdbc:mysql:")||user==null||user.isBlank())throw new IllegalArgumentException("Missing migration configuration");
  String password=Files.readString(Path.of("/run/secrets/VET_FLYWAY_PASSWORD")).strip();
  Flyway.configure().dataSource(url,user,password).locations("classpath:db/migration")
   .cleanDisabled(true).baselineOnMigrate(false).createSchemas(false).validateOnMigrate(true).load().migrate();
 }
}
