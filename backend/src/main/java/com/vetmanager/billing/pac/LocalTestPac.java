package com.vetmanager.billing.pac;
import java.io.*;import java.nio.charset.StandardCharsets;import javax.xml.stream.*;
import org.apache.pdfbox.pdmodel.*;import org.apache.pdfbox.pdmodel.font.*;
/** Local contract test provider. It never contacts SAT, signs, certifies, or returns a fiscal UUID. */
public final class LocalTestPac implements PacAdapter{
 private final java.util.concurrent.ConcurrentMap<String,Result> results=new java.util.concurrent.ConcurrentHashMap<>();
 public Capabilities capabilities(){return new Capabilities("LOCAL_TEST_NO_FISCAL_VALUE","TEST",true,false);}
 public Result execute(Request request){
  if(request.action()==Action.CANCEL){var result=new Result(Outcome.TEST_CANCELLED,null,"TEST-"+request.requestKey(),null,null,
   ("PRUEBA LOCAL SIN VALIDEZ FISCAL. Cancelación de prueba: "+request.requestKey()).getBytes(StandardCharsets.UTF_8),"TEST_CANCELLED");results.put(request.requestKey(),result);return result;}
  if(request.action()==Action.STATUS){var result=results.get(request.requestKey());if(result!=null)return result;
   return new Result(request.previousState().equals("TEST_CANCELLED")?Outcome.TEST_CANCELLED:request.previousState().equals("TEST_VALIDATED")?Outcome.TEST_VALIDATED:Outcome.UNKNOWN,null,"TEST-"+request.requestKey(),null,null,null,"TEST_STATUS_ONLY");}
  return results.computeIfAbsent(request.requestKey(),key->new Result(Outcome.TEST_VALIDATED,null,"TEST-"+key,xml(request),pdf(request),null,"TEST_VALIDATED_NO_STAMP"));
 }
 private byte[] xml(Request request){
  try{
   var bytes=new ByteArrayOutputStream();var w=XMLOutputFactory.newFactory().createXMLStreamWriter(bytes,"UTF-8");
   w.writeStartDocument("UTF-8","1.0");w.writeStartElement("VetManagerFiscalTest");w.writeDefaultNamespace("urn:vetmanager:fiscal:test");
   w.writeAttribute("environment","TEST");w.writeAttribute("fiscalValue","NONE");
   w.writeStartElement("Notice");w.writeCharacters("PRUEBA LOCAL - SIN VALIDEZ FISCAL - NO ES CFDI - NO TIMBRADO");w.writeEndElement();
   w.writeStartElement("InternalRequestKey");w.writeCharacters(request.requestKey());w.writeEndElement();
   w.writeStartElement("Snapshot");w.writeCharacters(request.snapshot().toString());w.writeEndElement();w.writeEndElement();w.writeEndDocument();w.close();return bytes.toByteArray();
  }catch(XMLStreamException e){throw new PacFailure("TEST_XML_GENERATION",false);}
 }
 private byte[] pdf(Request request){
  try(var document=new PDDocument();var bytes=new ByteArrayOutputStream()){
   PDPage page=new PDPage();document.addPage(page);try(var stream=new PDPageContentStream(document,page)){
    stream.beginText();stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD),14);stream.newLineAtOffset(40,750);
    stream.showText("PRUEBA LOCAL - SIN VALIDEZ FISCAL");stream.newLineAtOffset(0,-24);
    stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA),11);stream.showText("NO ES CFDI. NO TIMBRADO. SIN UUID FISCAL.");stream.newLineAtOffset(0,-24);
    stream.showText("VetManager - solicitud interna: "+request.requestKey());stream.newLineAtOffset(0,-24);
    stream.showText("Venta: "+request.snapshot().path("saleId").asText()+" - Total de prueba: "+request.snapshot().path("total").asText()+" MXN");stream.newLineAtOffset(0,-24);
    stream.showText("Este documento solo verifica el contrato del adaptador.");stream.endText();
   }document.save(bytes);return bytes.toByteArray();
  }catch(IOException e){throw new PacFailure("TEST_PDF_GENERATION",false);}
 }
}
