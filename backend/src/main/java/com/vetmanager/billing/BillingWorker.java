package com.vetmanager.billing;
import java.util.*;import com.fasterxml.jackson.databind.JsonNode;import com.vetmanager.billing.pac.*;
import org.springframework.beans.factory.annotation.Value;import org.springframework.context.annotation.Profile;import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;import org.springframework.transaction.PlatformTransactionManager;import org.springframework.transaction.support.TransactionTemplate;
@Component @Profile("mysql")
public class BillingWorker{
 private final BillingRepository repo;private final PacAdapter pac;private final PacResultVerifier verifier;private final TransactionTemplate tx;private final boolean enabled;private final com.vetmanager.sales.FiscalSaleReader sales;
 private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(BillingWorker.class);
 BillingWorker(BillingRepository repo,PacAdapter pac,PacResultVerifier verifier,PlatformTransactionManager manager,com.vetmanager.sales.FiscalSaleReader sales,@Value("${vet.fiscal.worker-enabled:true}")boolean enabled){
  this.sales=sales;this.repo=repo;this.pac=pac;this.verifier=verifier;this.tx=new TransactionTemplate(manager);this.tx.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);this.enabled=enabled;
 }
 @Scheduled(fixedDelayString="${vet.fiscal.poll-ms:3000}") void scheduled(){if(enabled)try{processOne();}catch(RuntimeException e){LOG.warn("Fiscal worker failed: FISCAL_WORKER_DB; pending work retained");}}
 /** Claim and persist before calling PAC; no DB transaction is held across the external operation. */
 public boolean processOne(){
  var job=tx.execute(s->{repo.expire();return repo.claim();});if(job==null)return false;
  long previousBranch=com.vetmanager.branches.BranchScope.id();
  com.vetmanager.branches.BranchScope.set(repo.branch(job.invoice()));
  try{
   var invoice=tx.execute(s->repo.invoice(job.invoice()));JsonNode snapshot=tx.execute(s->repo.snapshot(job.invoice()));
   if(!invoice.provider().equals(pac.capabilities().name())||!invoice.environment().equals(pac.capabilities().environment())||!pac.capabilities().enabled()||pac.capabilities().environment().equals("LIVE")&&!pac.capabilities().productionReady())throw new PacFailure("PAC_PROVIDER_CHANGED",true);
   var request=new PacAdapter.Request(invoice.requestKey(),job.id(),PacAdapter.Action.valueOf(job.type()),snapshot,invoice.uuid(),job.data().path("input"),job.data().path("previousState").asText());
   if(job.type().equals("STAMP"))try{sales.paid(Long.parseLong(invoice.saleId()));}catch(com.vetmanager.sales.PosError e){throw new PacFailure("FISCAL_SALE_NOT_PAID",false);}
   PacAdapter.Result result=pac.execute(request);if(result==null)throw new PacFailure("PAC_EMPTY_RESPONSE",true);boolean allowed=switch(request.action()){
    case STAMP->Set.of(PacAdapter.Outcome.TEST_VALIDATED,PacAdapter.Outcome.STAMPED,PacAdapter.Outcome.REJECTED,PacAdapter.Outcome.UNKNOWN).contains(result.outcome());
    case CANCEL->Set.of(PacAdapter.Outcome.TEST_CANCELLED,PacAdapter.Outcome.CANCEL_PENDING,PacAdapter.Outcome.CANCELLED,PacAdapter.Outcome.REJECTED,PacAdapter.Outcome.UNKNOWN).contains(result.outcome());
    case STATUS->true;
   };
   String prior=job.data().path("previousState").asText();
   if(job.type().equals("STATUS")&&(prior.equals("TEST_CANCELLED")&&result.outcome()!=PacAdapter.Outcome.TEST_CANCELLED||prior.equals("CANCELLED")&&result.outcome()!=PacAdapter.Outcome.CANCELLED))throw new PacFailure("PAC_TERMINAL_STATE_CONFLICT",true);
   if(!allowed)throw new PacFailure("PAC_ENVIRONMENT_VIOLATION",true);
   verifier.verify(invoice,snapshot,result);
   tx.executeWithoutResult(s->finish(job,result));
  }catch(PacFailure e){tx.executeWithoutResult(s->fail(job,safe(e.code),e.uncertain));}
  catch(RuntimeException e){tx.executeWithoutResult(s->fail(job,"PAC_UNEXPECTED_ERROR",true));}
  finally{com.vetmanager.branches.BranchScope.set(previousBranch);}
  return true;
 }
 private void finish(BillingRepository.Job job,PacAdapter.Result result){
  if(!repo.running(job.id()))return;repo.lock(job.invoice());
  String state=switch(result.outcome()){
   case TEST_VALIDATED->"TEST_VALIDATED";case TEST_CANCELLED->"TEST_CANCELLED";case STAMPED,ACTIVE->"STAMPED";
   case CANCEL_PENDING->"CANCEL_PENDING";case CANCELLED->"CANCELLED";case NOT_FOUND,UNKNOWN->"UNKNOWN";case REJECTED->job.data().path("previousState").asText().equals("DRAFT")?"REJECTED":job.data().path("previousState").asText();
  };
  if(result.outcome()==PacAdapter.Outcome.REJECTED&&job.type().equals("STAMP"))state="REJECTED";
  boolean uncertain=state.equals("UNKNOWN"),rejected=result.outcome()==PacAdapter.Outcome.REJECTED;
  if(result.xml()!=null)repo.document(job.invoice(),job.id(),"XML",result.xml(),BillingService.hash(result.xml()));
  if(result.pdf()!=null)repo.document(job.invoice(),job.id(),"PDF",result.pdf(),BillingService.hash(result.pdf()));
  if(result.acknowledgement()!=null)repo.document(job.invoice(),job.id(),"ACK",result.acknowledgement(),BillingService.hash(result.acknowledgement()));
  repo.result(job.invoice(),state,result.uuid()==null?null:result.uuid().toUpperCase(Locale.ROOT),result.providerReference());
  String code=safe(result.code());repo.complete(job.id(),uncertain?"UNCERTAIN":rejected?"FAILED":"SUCCEEDED",code);
  repo.event(job.actor(),"INVOICE",job.invoice(),job.type()+"_RESULT",code,Map.of("operationId",job.id(),"state",state));
 }
 private void fail(BillingRepository.Job job,String code,boolean uncertain){
  if(!repo.running(job.id()))return;repo.lock(job.invoice());
  String previous=job.data().path("previousState").asText();
  repo.state(job.invoice(),Set.of("TEST_CANCELLED","CANCELLED","VOID").contains(previous)?previous:uncertain?"UNKNOWN":job.type().equals("STAMP")?"REJECTED":previous);repo.complete(job.id(),uncertain?"UNCERTAIN":"FAILED",code);
  repo.event(job.actor(),"INVOICE",job.invoice(),"ERROR",code,Map.of("operationId",job.id(),"uncertain",uncertain));
 }
 private String safe(String code){
  if(code==null)return "PAC_RESPONSE";
  if(code.matches("CFDI[0-9]{5}"))return code;
  return Set.of("TEST_VALIDATED_NO_STAMP","TEST_CANCELLED","TEST_STATUS_ONLY","PAC_ENVIRONMENT_VIOLATION","PAC_DOCUMENT_TOO_LARGE","PAC_INVALID_DOCUMENT","PAC_INVALID_REFERENCE","PAC_INVALID_STAMP","PAC_STAMP_MISMATCH","PAC_MISSING_CANCELLATION_ACK","PAC_PROVIDER_CHANGED","PAC_EMPTY_RESPONSE","PAC_TIMEOUT","PAC_UNEXPECTED_ERROR","PAC_PRODUCTION_NOT_CONFIGURED","TEST_XML_GENERATION","TEST_PDF_GENERATION","FISCAL_SALE_NOT_PAID","PAC_TERMINAL_STATE_CONFLICT").contains(code)?code:"PAC_FAILURE";
 }
}
