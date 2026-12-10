package com.vetmanager.medical;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class PrescriptionPdfTest {
    @Test
    void preservesAccentsAndPaginatesLongInstructions() throws Exception {
        var clinic=new Prescription.Clinic("Clínica VetManager - Demostración","Calle Ejemplo 123, Ciudad de prueba",
                "Contacto de demostración");
        var snapshot=new Prescription.Snapshot(clinic,new Prescription.Professional("Dra. Ángela Muñoz","DEMO-001"),
                "1","Luna - Paciente ficticio","DEMO-01","Especie de demostración","Responsable ficticio","America/Mexico_City");
        var items=IntStream.rangeClosed(1,4).mapToObj(index -> new PrescriptionItem("Medicamento ficticio "+index,
                new BigDecimal("0.125"),"µg","Vía indicada por el profesional",
                new TreatmentSchedule("Frecuencia de demostración","Duración de demostración",null,null),
                "Indicación de prueba para verificar la legibilidad del documento y su salto de página. ".repeat(10))).toList();
        var prescription=new Prescription("18","16",2,Instant.parse("2026-11-05T18:00:00Z"),
                "Aclaración de indicaciones conservando la receta original.",snapshot,
                new Treatment("Indicaciones ficticias introducidas por el profesional. Caracteres de prueba 温."),items);
        byte[] pdf=new PrescriptionPdf().generate(prescription);
        Path output=Path.of("target","receta-paginacion.pdf");
        Files.write(output,pdf);
        try (var document=Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isGreaterThan(1);
            String text=new PDFTextStripper().getText(document);
            assertThat(text).contains("Ángela Muñoz","µg","Medicamento ficticio 4","[U+6E29]","Sustituye la versión 1");
            var renderer=new PDFRenderer(document);
            for (int page=0;page<document.getNumberOfPages();page++) {
                ImageIO.write(renderer.renderImageWithDPI(page,110),"png",
                        Path.of("target","receta-paginacion-"+(page+1)+".png").toFile());
            }
        }
        var previewItem=new PrescriptionItem("Medicamento de demostración",BigDecimal.ONE,"unidad",
                "Vía indicada por el profesional",new TreatmentSchedule("Según indicación registrada",
                "Según duración registrada",null,null),"Datos ficticios para revisar el formato.");
        var preview=new Prescription("18","16",1,Instant.parse("2026-11-05T18:00:00Z"),null,snapshot,
                new Treatment("Las indicaciones y la dosis las introduce y valida el veterinario responsable. "
                        +"Este documento contiene datos ficticios de demostración."),List.of(previewItem));
        byte[] sample=new PrescriptionPdf().generate(preview);
        Files.write(Path.of("target","receta-demostracion.pdf"),sample);
        try (var document=Loader.loadPDF(sample)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            ImageIO.write(new PDFRenderer(document).renderImageWithDPI(0,110),"png",
                    Path.of("target","receta-demostracion.png").toFile());
        }
    }
}
