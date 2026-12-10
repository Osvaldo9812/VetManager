package com.vetmanager.common.files;
import org.junit.jupiter.api.Test;import static org.assertj.core.api.Assertions.*;
class ClinicalDocumentsTest {
 @Test void rejectsTraversalControlsActiveFormatsAndMismatchedExtension(){byte[] pdf="%PDF-test".getBytes(java.nio.charset.StandardCharsets.US_ASCII);for(String name:new String[]{"../outside.pdf","folder/document.pdf","header\r\nInjected.pdf","wrong.png"})assertThatThrownBy(()->ClinicalDocuments.validate(name,pdf)).isInstanceOf(ClinicalDocuments.InvalidFile.class);assertThatThrownBy(()->ClinicalDocuments.validate("script.svg","<svg onload='alert(1)'/>".getBytes())).isInstanceOf(ClinicalDocuments.InvalidFile.class);}
 @Test void enforcesSizeAndAllowsOnlyConsistentSignatures(){assertThatThrownBy(()->ClinicalDocuments.validate("large.pdf",new byte[2*1024*1024+1])).isInstanceOf(ClinicalDocuments.InvalidFile.class);assertThatThrownBy(()->ClinicalDocuments.validate("empty.pdf",new byte[0])).isInstanceOf(ClinicalDocuments.InvalidFile.class);assertThat(ClinicalDocuments.validate("test.pdf","%PDF-1.7 synthetic".getBytes()).type()).isEqualTo("application/pdf");}
}
