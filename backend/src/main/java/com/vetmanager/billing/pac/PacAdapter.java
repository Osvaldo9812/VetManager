package com.vetmanager.billing.pac;
import com.fasterxml.jackson.databind.JsonNode;
/** A real implementation must use the stable requestKey to reconcile uncertain external outcomes. */
public interface PacAdapter{
 enum Action{STAMP,CANCEL,STATUS}
 enum Outcome{TEST_VALIDATED,TEST_CANCELLED,STAMPED,ACTIVE,CANCEL_PENDING,CANCELLED,NOT_FOUND,UNKNOWN,REJECTED}
 record Capabilities(String name,String environment,boolean enabled,boolean productionReady){}
 record Request(String requestKey,String operationKey,Action action,JsonNode snapshot,String uuid,JsonNode command,String previousState){}
 record Result(Outcome outcome,String uuid,String providerReference,byte[] xml,byte[] pdf,byte[] acknowledgement,String code){}
 Capabilities capabilities();
 Result execute(Request request);
}
