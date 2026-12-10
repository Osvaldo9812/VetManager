package com.vetmanager.billing;
import java.io.ByteArrayInputStream;import javax.xml.XMLConstants;import javax.xml.parsers.DocumentBuilderFactory;
import com.vetmanager.billing.BillingDtos.Invoice;import com.vetmanager.billing.pac.*;import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.context.annotation.Profile;import org.springframework.stereotype.Component;
@Component @Profile("mysql")
class PacResultVerifier{
 void verify(Invoice invoice,JsonNode snapshot,PacAdapter.Result result){
  boolean test=invoice.environment().equals("TEST");
  if(test&&(result.uuid()!=null||SetHolder.LIVE.contains(result.outcome())))throw new PacFailure("PAC_ENVIRONMENT_VIOLATION",true);
  if(!test&&SetHolder.TEST.contains(result.outcome()))throw new PacFailure("PAC_ENVIRONMENT_VIOLATION",true);
  if(result.xml()!=null&&result.xml().length>8*1024*1024||result.pdf()!=null&&result.pdf().length>8*1024*1024||result.acknowledgement()!=null&&result.acknowledgement().length>2*1024*1024)throw new PacFailure("PAC_DOCUMENT_TOO_LARGE",true);
  if(result.pdf()!=null&&(result.pdf().length<5||!new String(result.pdf(),0,5,java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-")))throw new PacFailure("PAC_INVALID_DOCUMENT",true);
  if(result.providerReference()!=null&&(!result.providerReference().matches("[A-Za-z0-9._:/-]{1,160}")))throw new PacFailure("PAC_INVALID_REFERENCE",true);
  if(result.outcome()==PacAdapter.Outcome.STAMPED||result.outcome()==PacAdapter.Outcome.ACTIVE&&invoice.uuid()==null){
   if(test||result.uuid()==null||!result.uuid().matches("[0-9A-Fa-f]{8}(-[0-9A-Fa-f]{4}){3}-[0-9A-Fa-f]{12}")||result.xml()==null||result.pdf()==null)throw new PacFailure("PAC_INVALID_STAMP",true);
   var root=parse(result.xml());var stamps=root.getElementsByTagNameNS("http://www.sat.gob.mx/TimbreFiscalDigital","TimbreFiscalDigital");
   if(!root.getNamespaceURI().equals("http://www.sat.gob.mx/cfd/4")||!root.getLocalName().equals("Comprobante")||!root.getAttribute("Version").equals("4.0")||stamps.getLength()!=1)throw new PacFailure("PAC_INVALID_STAMP",true);
   var stamp=(org.w3c.dom.Element)stamps.item(0);
   if(!stamp.getAttribute("UUID").equalsIgnoreCase(result.uuid())||new java.math.BigDecimal(root.getAttribute("Total")).compareTo(new java.math.BigDecimal(snapshot.path("total").asText()))!=0||!root.getAttribute("Moneda").equals(snapshot.path("currency").asText()))throw new PacFailure("PAC_STAMP_MISMATCH",true);
   matchRfc(root,"Emisor",snapshot.path("issuer").path("fiscal").path("rfc").asText());matchRfc(root,"Receptor",snapshot.path("client").path("fiscal").path("rfc").asText());
  }
  if(invoice.uuid()!=null&&result.uuid()!=null&&!invoice.uuid().equalsIgnoreCase(result.uuid()))throw new PacFailure("PAC_STAMP_MISMATCH",true);
  if(test&&result.xml()!=null){var root=parse(result.xml());if(!"urn:vetmanager:fiscal:test".equals(root.getNamespaceURI())||!root.getAttribute("fiscalValue").equals("NONE")||root.getElementsByTagNameNS("http://www.sat.gob.mx/TimbreFiscalDigital","TimbreFiscalDigital").getLength()!=0)throw new PacFailure("PAC_ENVIRONMENT_VIOLATION",true);}
  if(result.outcome()==PacAdapter.Outcome.CANCELLED&&result.acknowledgement()==null)throw new PacFailure("PAC_MISSING_CANCELLATION_ACK",true);
 }
 private void matchRfc(org.w3c.dom.Element root,String name,String expected){
  var nodes=root.getElementsByTagNameNS("http://www.sat.gob.mx/cfd/4",name);
  if(nodes.getLength()!=1||!((org.w3c.dom.Element)nodes.item(0)).getAttribute("Rfc").equals(expected))throw new PacFailure("PAC_STAMP_MISMATCH",true);
 }
 private org.w3c.dom.Element parse(byte[] xml){
  try{var f=DocumentBuilderFactory.newInstance();f.setNamespaceAware(true);f.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
   f.setFeature("http://xml.org/sax/features/external-general-entities",false);f.setFeature("http://xml.org/sax/features/external-parameter-entities",false);
   f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");f.setXIncludeAware(false);f.setExpandEntityReferences(false);
   var builder=f.newDocumentBuilder();builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler(){@Override public void fatalError(org.xml.sax.SAXParseException e)throws org.xml.sax.SAXException{throw e;}});
   return builder.parse(new ByteArrayInputStream(xml)).getDocumentElement();
  }catch(Exception e){throw new PacFailure("PAC_INVALID_DOCUMENT",true);}
 }
 private static final class SetHolder{
  static final java.util.Set<PacAdapter.Outcome> LIVE=java.util.Set.of(PacAdapter.Outcome.STAMPED,PacAdapter.Outcome.CANCELLED,PacAdapter.Outcome.CANCEL_PENDING,PacAdapter.Outcome.ACTIVE);
  static final java.util.Set<PacAdapter.Outcome> TEST=java.util.Set.of(PacAdapter.Outcome.TEST_VALIDATED,PacAdapter.Outcome.TEST_CANCELLED);
 }
}
