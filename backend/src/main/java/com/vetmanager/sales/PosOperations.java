package com.vetmanager.sales;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
/** Caller owns the transaction and takes the actor lock before using this ledger. */
@Component @Profile("mysql")
public class PosOperations{
 private final JdbcClient db;private final ObjectMapper json;
 PosOperations(JdbcClient db,ObjectMapper json){this.db=db;this.json=json;}
 public String hash(Object input){
  try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(input)));}
  catch(java.io.IOException|NoSuchAlgorithmException ex){throw new IllegalStateException("No se pudo identificar la operación.",ex);}
 }
 public Long replay(UUID id,long actor,String type,String hash){
  var rows=db.sql("SELECT recurso_id,creado_por,tipo,huella FROM pos_operacion WHERE id=?").param(id.toString()).query((r,n)->new Object[]{r.getLong(1),r.getLong(2),r.getString(3),r.getString(4)}).list();
  if(rows.isEmpty())return null;var previous=rows.getFirst();
  if(!previous[1].equals(actor)||!previous[2].equals(type)||!previous[3].equals(hash))throw new PosError(409,"La clave de operación ya se utilizó con otros datos.");
  return (Long)previous[0];
 }
 public void record(UUID id,long actor,String type,long resource,String hash){
  try{db.sql("INSERT INTO pos_operacion(id,tipo,recurso_id,huella,creado_por) VALUES (?,?,?,?,?)").params(id.toString(),type,resource,hash,actor).update();}
  catch(DataIntegrityViolationException ex){throw new PosError(409,"La clave de operación ya está en uso.");}
 }
 public void event(long actor,String resource,long id,String type,Object detail){
  try{db.sql("INSERT INTO pos_evento(tipo,recurso,recurso_id,detalle,creado_por) VALUES (?,?,?,?,?)").params(type,resource,id,json.writeValueAsString(detail),actor).update();}
  catch(com.fasterxml.jackson.core.JsonProcessingException ex){throw new IllegalStateException("No se pudo guardar la auditoría.",ex);}
 }
}
