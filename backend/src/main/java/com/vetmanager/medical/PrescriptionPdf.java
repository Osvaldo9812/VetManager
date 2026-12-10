package com.vetmanager.medical;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.stereotype.Component;

@Component
class PrescriptionPdf {
    private static final Color INK=new Color(23,48,68);
    private static final Color ACCENT=new Color(11,105,116);
    private static final float LEFT=48, WIDTH=499, BOTTOM=65;

    byte[] generate(Prescription prescription) {
        try (PDDocument document=new PDDocument();
             InputStream regular=getClass().getResourceAsStream("/fonts/Vera.ttf");
             InputStream bold=getClass().getResourceAsStream("/fonts/VeraBd.ttf")) {
            if (regular==null || bold==null) throw new IOException("Faltan fuentes de la receta.");
            PDType0Font normal=PDType0Font.load(document,regular);
            PDType0Font heading=PDType0Font.load(document,bold);
            document.getDocumentInformation().setTitle("Receta "+prescription.id()+" - versión "+prescription.version());
            document.getDocumentInformation().setAuthor(prescription.snapshot().veterinarian().name());
            try (Layout layout=new Layout(document,normal,heading,prescription)) {
                var snapshot=prescription.snapshot();
                layout.section("PACIENTE");
                layout.text(snapshot.patient()+"  |  "+snapshot.species()+"  |  "+snapshot.patientCode());
                layout.text("Responsable  "+(snapshot.owner()==null ? "Sin dato registrado" : snapshot.owner()));
                layout.text("Consulta #"+prescription.consultationId());
                layout.section("PROFESIONAL RESPONSABLE");
                layout.text(snapshot.veterinarian().name());
                layout.text("Registro profesional  "+snapshot.veterinarian().registration());
                if (prescription.version()>1) {
                    layout.section("CORRECCIÓN");
                    layout.text("Sustituye la versión "+(prescription.version()-1)+". "+prescription.correctionReason());
                }
                layout.section("PRESCRIPCIÓN");
                int index=0;
                for (PrescriptionItem item:prescription.items()) {
                    layout.item(++index+". "+item.medicine());
                    layout.text("Dosis  "+item.dose().stripTrailingZeros().toPlainString()+" "+item.unit()+"  |  Vía  "+item.route());
                    layout.text("Frecuencia  "+item.schedule().frequency());
                    layout.text("Duración  "+item.schedule().duration());
                    if (item.schedule().startsOn()!=null) layout.text("Inicio  "+item.schedule().startsOn());
                    if (item.schedule().endsOn()!=null) layout.text("Fin  "+item.schedule().endsOn());
                    if (item.instructions()!=null && !item.instructions().isBlank()) layout.text(item.instructions());
                    layout.gap(9);
                }
                layout.section("INDICACIONES DEL TRATAMIENTO");
                layout.text(prescription.treatment().instructions());
                layout.signature(snapshot.veterinarian().name());
            }
            int total=document.getNumberOfPages();
            for (int page=0;page<total;page++) {
                try (PDPageContentStream footer=new PDPageContentStream(document,document.getPage(page),
                        PDPageContentStream.AppendMode.APPEND,true,true)) {
                    footer.setStrokingColor(ACCENT);
                    footer.moveTo(LEFT,48);
                    footer.lineTo(547,48);
                    footer.stroke();
                    footer.beginText();
                    footer.setNonStrokingColor(INK);
                    footer.setFont(normal,8);
                    footer.newLineAtOffset(LEFT,33);
                    footer.showText("VetManager  |  Receta #"+prescription.id()+"  |  Versión "+prescription.version());
                    footer.endText();
                    footer.beginText();
                    footer.setFont(normal,8);
                    footer.newLineAtOffset(465,33);
                    footer.showText((page+1)+" / "+total);
                    footer.endText();
                }
            }
            var output=new ByteArrayOutputStream();
            document.save(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo generar el documento de receta.",ex);
        }
    }

    private static final class Layout implements AutoCloseable {
        private final PDDocument document;
        private final PDType0Font regular;
        private final PDType0Font bold;
        private final Prescription prescription;
        private PDPageContentStream stream;
        private float y;

        Layout(PDDocument document,PDType0Font regular,PDType0Font bold,Prescription prescription) throws IOException {
            this.document=document;
            this.regular=regular;
            this.bold=bold;
            this.prescription=prescription;
            page();
        }

        void page() throws IOException {
            if (stream!=null) stream.close();
            var page=new PDPage(PDRectangle.A4);
            document.addPage(page);
            stream=new PDPageContentStream(document,page);
            y=792;
            var clinic=prescription.snapshot().clinic();
            lines(clinic.name().replaceAll("\\s+"," ").strip(),bold,16,21);
            lines(clinic.address().replaceAll("\\s+"," ").strip(),regular,9,13);
            lines(clinic.contact().replaceAll("\\s+"," ").strip(),regular,9,13);
            y-=6;
            lines("RECETA VETERINARIA  #"+prescription.id()+"  /  V"+prescription.version(),bold,11,17);
            String date=DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of(prescription.snapshot().zone()))
                    .format(prescription.issuedAt());
            lines("Emitida  "+date+"  ("+prescription.snapshot().zone()+")",regular,9,14);
            y-=8;
            stream.setStrokingColor(ACCENT);
            stream.moveTo(LEFT,y);
            stream.lineTo(547,y);
            stream.stroke();
            y-=23;
        }

        void section(String title) throws IOException {
            ensure(48);
            lines(title,bold,10,16);
            y-=4;
        }

        void item(String title) throws IOException {
            ensure(45);
            paragraph(title,bold,11,16);
        }

        void text(String text) throws IOException { paragraph(text,regular,10,15); }
        void gap(float height) { y-=height; }

        void signature(String name) throws IOException {
            ensure(110);
            y-=35;
            stream.setStrokingColor(INK);
            stream.moveTo(LEFT,y);
            stream.lineTo(300,y);
            stream.stroke();
            y-=18;
            text("Firma del profesional");
            text(name);
        }

        private void paragraph(String text,PDType0Font font,float size,float lineHeight) throws IOException {
            for (String line:wrap(text,font,size)) {
                ensure(lineHeight);
                line(line,font,size);
                y-=lineHeight;
            }
        }

        private void lines(String text,PDType0Font font,float size,float lineHeight) throws IOException {
            for (String line:wrap(text,font,size)) {
                line(line,font,size);
                y-=lineHeight;
            }
        }

        private void ensure(float space) throws IOException { if (y-space<BOTTOM) page(); }

        private void line(String text,PDType0Font font,float size) throws IOException {
            stream.beginText();
            stream.setNonStrokingColor(font==bold ? ACCENT : INK);
            stream.setFont(font,size);
            stream.newLineAtOffset(LEFT,y);
            stream.showText(text);
            stream.endText();
        }

        private List<String> wrap(String value,PDType0Font font,float size) throws IOException {
            String safe=safe(value==null ? "" : value,font);
            var lines=new ArrayList<String>();
            for (String paragraph:safe.replace("\r\n","\n").replace('\r','\n').split("\n",-1)) {
                String remaining=paragraph.strip();
                if (remaining.isEmpty()) { lines.add(""); continue; }
                while (font.getStringWidth(remaining)*size/1000>WIDTH) {
                    int end=0,lastSpace=-1;
                    for (int index=0;index<remaining.length();) {
                        int next=index+Character.charCount(remaining.codePointAt(index));
                        if (font.getStringWidth(remaining.substring(0,next))*size/1000>WIDTH) break;
                        end=next;
                        if (Character.isWhitespace(remaining.charAt(index))) lastSpace=index;
                        index=next;
                    }
                    if (lastSpace>0) end=lastSpace;
                    if (end==0) end=Character.charCount(remaining.codePointAt(0));
                    lines.add(remaining.substring(0,end).stripTrailing());
                    remaining=remaining.substring(end).stripLeading();
                }
                if (!remaining.isEmpty()) lines.add(remaining);
            }
            return lines;
        }

        private String safe(String value,PDType0Font font) {
            var result=new StringBuilder();
            value.codePoints().forEach(code -> {
                if (code=='\n' || code=='\r') { result.appendCodePoint(code); return; }
                if (Character.isISOControl(code)) { result.append(' '); return; }
                String character=new String(Character.toChars(code));
                try { font.encode(character); result.append(character); }
                catch (IllegalArgumentException | IOException ex) { result.append("[U+").append(Integer.toHexString(code).toUpperCase()).append(']'); }
            });
            return result.toString();
        }

        @Override public void close() throws IOException { if (stream!=null) stream.close(); }
    }
}
