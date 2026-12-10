package com.vetmanager.reports;
import java.math.BigDecimal;import java.time.*;import java.util.*;import java.nio.charset.StandardCharsets;import java.security.*;
import com.vetmanager.branches.*;import com.vetmanager.inventory.InventoryStock;import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;import org.springframework.stereotype.Service;import org.springframework.jdbc.core.simple.JdbcClient;import org.springframework.transaction.annotation.Transactional;import org.springframework.beans.factory.annotation.Value;
@Service @Profile("mysql")
class ExpenseService {
 record Input(@NotNull UUID operationId,@NotNull LocalDate date,@NotBlank @Size(max=80)String category,@NotBlank @Size(max=160)String concept,@NotNull @DecimalMin("0.01") @Digits(integer=12,fraction=2)BigDecimal amount,@NotBlank @Size(max=120)String reference){}
 record Reverse(@NotNull UUID operationId,@NotBlank @Size(max=120)String reason){}
 private final JdbcClient db;private final InventoryStock actors;private final ZoneId zone;
 ExpenseService(JdbcClient db,InventoryStock actors,@Value("${vet.agenda.zone:America/Mexico_City}")String zone){this.db=db;this.actors=actors;this.zone=ZoneId.of(zone);}
 @Transactional public long create(long actor,Input input){actors.lockActor(actor);if(input.date().isAfter(LocalDate.now(zone)))throw new BranchError(422,"El gasto pagado no puede tener fecha futura.");String hash=hash(actor+":"+BranchScope.id()+":"+input);Long replay=replay(input.operationId(),hash);if(replay!=null)return replay;return insert(actor,input.operationId(),hash,input.date(),input.category(),input.concept(),input.amount(),input.reference(),null);}
 @Transactional public long reverse(long actor,long id,Reverse input){actors.lockActor(actor);String hash=hash(actor+":"+BranchScope.id()+":"+id+":"+input);Long replay=replay(input.operationId(),hash);if(replay!=null)return replay;
  var row=db.sql("SELECT * FROM gasto_administrativo WHERE id=? AND sucursal_id=? AND original_id IS NULL FOR UPDATE").params(id,BranchScope.id()).query(new org.springframework.jdbc.core.ColumnMapRowMapper()).optional().orElseThrow(()->new BranchError(404,"Gasto original no encontrado."));
  if(db.sql("SELECT COUNT(*) FROM gasto_administrativo WHERE original_id=?").param(id).query(Integer.class).single()>0)throw new BranchError(409,"El gasto ya fue revertido.");
  return insert(actor,input.operationId(),hash,LocalDate.now(zone),row.get("categoria").toString(),"Reversión #"+id,((BigDecimal)row.get("importe")).negate(),input.reason(),id);
 }
 private Long replay(UUID key,String hash){var row=db.sql("SELECT id,huella FROM gasto_administrativo WHERE operacion_id=?").param(key.toString()).query(new org.springframework.jdbc.core.ColumnMapRowMapper()).optional();if(row.isEmpty())return null;if(!row.get().get("huella").equals(hash))throw new BranchError(409,"La operación ya se usó con otros datos.");return ((Number)row.get().get("id")).longValue();}
 private long insert(long actor,UUID key,String hash,LocalDate date,String category,String concept,BigDecimal amount,String reference,Long original){db.sql("INSERT INTO gasto_administrativo(sucursal_id,fecha,categoria,concepto,importe,moneda,referencia,original_id,operacion_id,huella,creado_por) VALUES (?,?,?,?,?,'MXN',?,?,?,?,?)").params(BranchScope.id(),date,category.strip(),concept.strip(),amount,reference.strip(),original,key.toString(),hash,actor).update();return db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();}
 private String hash(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
}
