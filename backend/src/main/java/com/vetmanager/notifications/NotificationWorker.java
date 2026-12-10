package com.vetmanager.notifications;

import java.time.*;import java.util.*;
import static com.vetmanager.notifications.NotificationModels.*;import static com.vetmanager.notifications.NotificationRepository.utc;
import org.springframework.beans.factory.annotation.Value;import org.springframework.context.annotation.Profile;import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;import org.springframework.transaction.PlatformTransactionManager;import org.springframework.transaction.support.TransactionTemplate;

@Component @Profile("mysql")
public class NotificationWorker {
 private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(NotificationWorker.class);
 private final NotificationRepository repo;private final NotificationEmailSender email;private final TransactionTemplate tx;
 private final ZoneId zone;private final boolean enabled,external;
 NotificationWorker(NotificationRepository repo,NotificationEmailSender email,PlatformTransactionManager manager,
  @Value("${vet.agenda.zone:America/Mexico_City}")String zone,@Value("${vet.notifications.worker-enabled:false}")boolean enabled,@Value("${vet.notifications.external-enabled:false}")boolean external){
  this.repo=repo;this.email=email;this.zone=ZoneId.of(zone);this.enabled=enabled;this.external=external;tx=new TransactionTemplate(manager);tx.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);
 }
 public boolean externalEnabled(){return external;}
 public String readiness(){return email.readiness();}
 @Scheduled(fixedDelayString="${vet.notifications.poll-ms:30000}") void scheduled(){if(enabled)runCycle();}
 @Async("notificationExecutor") public void runAsync(){runCycle();}
 public void runCycle(){try{generate();for(int i=0;i<50&&processOne();i++){} }catch(RuntimeException e){LOG.warn("Notification cycle stopped: NOTIFICATION_WORKER_ERROR; queued work retained");}}
 public int generate(){int total=0;Instant now=repo.now();for(long branch:repo.activeBranches()){
  var rules=repo.rules(branch);for(Rule rule:rules){if(!rule.enabled())continue;Integer generated=tx.execute(s->{int count=0;var stockRecipients=rule.type()==Kind.LOW_STOCK||rule.type()==Kind.EXPIRY?repo.stockUsers(branch):List.<Long>of();for(Source source:repo.sources(branch,rule,now,zone)){
   int marker=repo.sql("INSERT IGNORE INTO notificacion_generada(sucursal_id,tipo,canal,origen_id,marca) VALUES (?,?,?,?,?)").params(branch,rule.type().name(),rule.channel().name(),source.id(),source.stamp()).update();if(marker==0)continue;
   var users=source.user()==null?stockRecipients:repo.clinicalUserAllowed(branch,source.user(),rule.type())?List.of(source.user()):List.<Long>of();
   for(long user:users){var pref=repo.preference(branch,"U"+user,rule.type(),rule.channel());if(rule.channel()==Channel.INTERNAL||pref.isPresent()&&pref.get().enabled())count+=enqueue(branch,rule,source,user,null,now);}
   if(rule.channel()!=Channel.INTERNAL&&source.owner()!=null&&repo.preference(branch,"O"+source.owner(),rule.type(),rule.channel()).map(Preference::enabled).orElse(false))count+=enqueue(branch,rule,source,null,source.owner(),now);
  }return count;});total+=generated==null?0:generated;}
 }return total;}
 private String dateOnly(Rule rule,String template){return rule.type()==Kind.VACCINE||rule.type()==Kind.DEWORMING?template.replace("{time}","sin hora programada"):template;}
 private int enqueue(long branch,Rule rule,Source source,Long user,Long owner,Instant now){
  String clinic=repo.clinic(branch);String subject=NotificationTemplates.render(dateOnly(rule,rule.subject()),clinic,source.eventAt(),zone),body=NotificationTemplates.render(dateOnly(rule,rule.body()),clinic,source.eventAt(),zone);
  Instant expires=switch(rule.type()){case APPOINTMENT,FOLLOW_UP->source.eventAt();case VACCINE,DEWORMING->source.eventAt().atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant();default->now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant();};
  if(!expires.isAfter(now))return 0;
  return repo.sql("""
   INSERT IGNORE INTO notificacion(sucursal_id,tipo,canal,origen_id,marca,destinatario,usuario_id,propietario_id,asunto,cuerpo,plantilla_version,programada_en,vence_en,proximo_intento)
   VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)
   """).params(branch,rule.type().name(),rule.channel().name(),source.id(),source.stamp(),user==null?"O"+owner:"U"+user,user,owner,subject,body,rule.version(),utc(now),utc(expires),utc(now)).update();
 }
 public boolean processOne(){Job job=tx.execute(s->claim());if(job==null)return false;
  // Claim transaction has committed; SMTP I/O does not hold row locks or a database connection.
  if(job.channel()==Channel.INTERNAL){tx.executeWithoutResult(s->finish(job,"CREATED","INTERNAL_CREATED"));return true;}
  String destination=tx.execute(s->{String rejected=eligibility(job,repo.now());if(rejected!=null){finish(job,"SKIPPED",rejected);return null;}return repo.preference(job.branch(),job.recipient(),job.type(),job.channel()).orElseThrow().destination();});
  if(destination==null)return true;
  try{email.send(job.id(),destination,job.subject(),job.body());tx.executeWithoutResult(s->finish(job,"ACCEPTED","SMTP_ACCEPTED"));}
  catch(NotificationEmailSender.Failure failure){tx.executeWithoutResult(s->finish(job,failure.uncertain?"UNKNOWN":failure.retryable&&job.attempts()<3?"RETRY":"FAILED",safe(failure.code)));}
  catch(RuntimeException failure){tx.executeWithoutResult(s->finish(job,"UNKNOWN","TRANSPORT_RESULT_UNCERTAIN"));}
  return true;
 }
 private Job claim(){
  Instant now=repo.now();
  // Expired leases are never blindly resent through an external channel.
  repo.sql("UPDATE notificacion SET estado=IF(canal='INTERNAL' AND intentos<3,'RETRY','UNKNOWN'),codigo='WORKER_LEASE_EXPIRED',proximo_intento=UTC_TIMESTAMP(6),bloqueo=NULL WHERE estado='PROCESSING' AND bloqueada_en<DATE_SUB(UTC_TIMESTAMP(6),INTERVAL 5 MINUTE)").update();
  var key=repo.sql("SELECT id FROM notificacion WHERE estado IN ('QUEUED','RETRY') AND intentos<3 AND proximo_intento<=UTC_TIMESTAMP(6) AND programada_en<=UTC_TIMESTAMP(6) ORDER BY proximo_intento,id LIMIT 1 FOR UPDATE SKIP LOCKED").query(Long.class).optional();if(key.isEmpty())return null;Job before=repo.job(key.get());
  String rejected=eligibility(before,now);if(rejected!=null){String state=rejected.equals("EXTERNAL_DISABLED")||rejected.equals("EMAIL_NOT_AUTHORIZED")||rejected.equals("SMTP_NOT_CONFIGURED")||rejected.equals("WHATSAPP_NOT_IMPLEMENTED")?"BLOCKED":"SKIPPED";
   repo.sql("UPDATE notificacion SET estado=?,codigo=?,finalizada_en=UTC_TIMESTAMP(6) WHERE id=?").params(state,rejected,before.id()).update();repo.sql("INSERT INTO notificacion_intento(notificacion_id,numero,resultado,codigo) VALUES (?,?,?,?)").params(before.id(),before.attempts(),state,rejected).update();
   // Return a non-dispatch sentinel so a blocked item cannot starve the next job.
   return new Job(-1,before.branch(),before.type(),Channel.INTERNAL,0,"","",null,null,"","",0,now,"");
  }
  String lock=UUID.randomUUID().toString();repo.sql("UPDATE notificacion SET estado='PROCESSING',intentos=intentos+1,bloqueo=?,bloqueada_en=UTC_TIMESTAMP(6),codigo=NULL WHERE id=?").params(lock,before.id()).update();return repo.job(before.id());
 }
 private String eligibility(Job job,Instant now){
  if(!job.expires().isAfter(now))return "REMINDER_EXPIRED";
  if(repo.sql("SELECT COUNT(*) FROM sucursal WHERE id=? AND activo=TRUE").param(job.branch()).query(Integer.class).single()==0)return "BRANCH_INACTIVE";
  var rule=repo.rules(job.branch()).stream().filter(r->r.type()==job.type()&&r.channel()==job.channel()).findFirst();if(rule.isEmpty()||!rule.get().enabled())return "RULE_DISABLED";
  if(!repo.sourceValid(job,now,zone))return "SOURCE_CHANGED";
  if(job.user()!=null&&!repo.clinicalUserAllowed(job.branch(),job.user(),job.type()))return "RECIPIENT_NOT_AUTHORIZED";
  var pref=repo.preference(job.branch(),job.recipient(),job.type(),job.channel());if(pref.isPresent()&&!pref.get().enabled()||job.channel()!=Channel.INTERNAL&&pref.isEmpty())return "OPTED_OUT";
  if(job.owner()!=null&&!Objects.equals(repo.ownerContact(job.owner(),job.channel()),pref.orElseThrow().destination()))return "CONTACT_CHANGED";
  if(job.channel()==Channel.WHATSAPP)return "WHATSAPP_NOT_IMPLEMENTED";
  if(job.channel()==Channel.EMAIL){if(!external)return "EXTERNAL_DISABLED";if(!repo.emailAuthorized(job.branch()))return "EMAIL_NOT_AUTHORIZED";if(!email.readiness().equals("CONFIGURED_NOT_TESTED"))return "SMTP_NOT_CONFIGURED";}
  return null;
 }
 private void finish(Job job,String state,String code){if(job.id()<0)return;int changed=repo.sql("UPDATE notificacion SET estado=?,codigo=?,proximo_intento=DATE_ADD(UTC_TIMESTAMP(6),INTERVAL ? SECOND),finalizada_en=IF(?='RETRY',NULL,UTC_TIMESTAMP(6)),bloqueo=NULL WHERE id=? AND estado='PROCESSING' AND bloqueo=?").params(state,code,backoff(job.attempts()),state,job.id(),job.lock()).update();if(changed==1)repo.sql("INSERT INTO notificacion_intento(notificacion_id,numero,resultado,codigo) VALUES (?,?,?,?)").params(job.id(),job.attempts(),state,code).update();}
 static int backoff(int attempt){return switch(attempt){case 1->60;case 2->300;default->1800;};}
 private String safe(String code){return Set.of("SMTP_NOT_CONFIGURED","SMTP_AUTHENTICATION","SMTP_INVALID_MESSAGE","SMTP_CONNECTION_REFUSED","SMTP_RESULT_UNCERTAIN").contains(code)?code:"TRANSPORT_ERROR";}
}
