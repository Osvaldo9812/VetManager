package com.vetmanager.testing;

import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.utility.MountableFile;
import static org.assertj.core.api.Assertions.*;

/** Recovery drill uses disposable MySQL only. It never accepts an external database URL. */
@Testcontainers
class BackupRecoveryIT {
 @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.4").withDatabaseName("recovery_source").withUsername("recovery_it").withPassword(UUID.randomUUID().toString());
 @org.junit.jupiter.api.io.TempDir java.nio.file.Path temporary;
 @Test void encryptedDumpRestoresSchemaIdentityLinksAndBinaryDataWithoutChangingSource()throws Exception{
  long start=System.nanoTime();
  Flyway.configure().dataSource(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword()).cleanDisabled(true).load().migrate();
  byte[] document="DOCUMENTO SINTÉTICO DE RECUPERACIÓN".getBytes(StandardCharsets.UTF_8);
  try(var c=DriverManager.getConnection(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword())){
   try(var s=c.createStatement()){
    s.execute("INSERT INTO usuario(login,nombre,password_hash) VALUES ('recovery-test','Personal sintético','"+new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode(UUID.randomUUID().toString())+"')");
    s.execute("INSERT INTO usuario_rol(usuario_id,rol_id) SELECT u.id,r.id FROM usuario u JOIN rol r ON r.codigo='ADMIN' WHERE u.login='recovery-test'");
    s.execute("CREATE TABLE recovery_binary_fixture (id INT PRIMARY KEY, documento LONGBLOB NOT NULL)");
   }
   try(var s=c.prepareStatement("INSERT INTO recovery_binary_fixture VALUES (1,?)")){s.setBytes(1,document);s.executeUpdate();}
  }
  // Environment references are expanded inside the isolated container; no password in repository or command line.
  var dump=MYSQL.execInContainer("sh","-c","MYSQL_PWD=\"$MYSQL_PASSWORD\" mysqldump -u\"$MYSQL_USER\" --single-transaction --no-tablespaces --hex-blob --skip-comments \"$MYSQL_DATABASE\"");
  assertThat(dump.getExitCode()).as("mysqldump exit status").isZero();byte[] plain=dump.getStdout().getBytes(StandardCharsets.UTF_8);assertThat(plain.length).isGreaterThan(1000);
  var generator=KeyGenerator.getInstance("AES");generator.init(256);var key=generator.generateKey();byte[] iv=new java.security.SecureRandom().generateSeed(12);
  var cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key,new GCMParameterSpec(128,iv));byte[] encrypted=cipher.doFinal(plain);
  var backup=temporary.resolve("synthetic.sql.aesgcm");java.nio.file.Files.write(backup,encrypted);assertThat(new String(encrypted,StandardCharsets.ISO_8859_1)).doesNotContain("recovery-test");
  byte[] tampered=encrypted.clone();tampered[tampered.length-1]^=1;
  assertThatThrownBy(()->{var check=Cipher.getInstance("AES/GCM/NoPadding");check.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,iv));check.doFinal(tampered);}).isInstanceOf(AEADBadTagException.class);
  cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,iv));byte[] restored=cipher.doFinal(java.nio.file.Files.readAllBytes(backup));assertThat(restored).isEqualTo(plain);
  var sql=temporary.resolve("synthetic-restored.sql");java.nio.file.Files.write(sql,restored);MYSQL.copyFileToContainer(MountableFile.forHostPath(sql),"/tmp/restore-drill.sql");
  var restore=MYSQL.execInContainer("sh","-c","export MYSQL_PWD=\"$MYSQL_ROOT_PASSWORD\"; mysql -uroot -e 'CREATE DATABASE recovery_restored'; mysql -uroot recovery_restored < /tmp/restore-drill.sql");assertThat(restore.getExitCode()).as("mysql restore exit status").isZero();
  try(var c=DriverManager.getConnection(MYSQL.getJdbcUrl(),"root",MYSQL.getPassword());var s=c.createStatement()){
   try(var rows=s.executeQuery("SELECT COUNT(*) FROM recovery_restored.usuario_rol ur JOIN recovery_restored.usuario u ON u.id=ur.usuario_id WHERE u.login='recovery-test'")){assertThat(rows.next()).isTrue();assertThat(rows.getLong(1)).isEqualTo(1);}
   try(var rows=s.executeQuery("SELECT documento FROM recovery_restored.recovery_binary_fixture WHERE id=1")){assertThat(rows.next()).isTrue();assertThat(rows.getBytes(1)).isEqualTo(document);}
   try(var rows=s.executeQuery("SELECT COUNT(*) FROM recovery_source.usuario WHERE login='recovery-test'")){assertThat(rows.next()).isTrue();assertThat(rows.getLong(1)).isEqualTo(1);}
   try(var rows=s.executeQuery("SELECT COUNT(*) FROM recovery_restored.flyway_schema_history WHERE success=1")){assertThat(rows.next()).isTrue();assertThat(rows.getLong(1)).isEqualTo(21);}
   assertThatThrownBy(()->s.execute("INSERT INTO recovery_restored.usuario_rol(usuario_id,rol_id) VALUES(999999999,999999999)")).isInstanceOf(SQLException.class);
  }
  System.out.println("RECOVERY_DRILL elapsedSeconds="+java.time.Duration.ofNanos(System.nanoTime()-start).toSeconds()+" migrations=21 encrypted=true tamperRejected=true");
 }
}
