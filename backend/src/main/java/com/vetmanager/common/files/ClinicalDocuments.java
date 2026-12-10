package com.vetmanager.common.files;

import java.util.Locale;

/** Shared checks for clinical documents stored and downloaded as protected binary attachments. */
public final class ClinicalDocuments {
    private ClinicalDocuments() {}
    public record CheckedFile(String name,String type,byte[] bytes) {}
    public static final class InvalidFile extends RuntimeException {
        public final int status;
        InvalidFile(int status,String message) { super(message);this.status=status; }
    }

    public static CheckedFile validate(String name,byte[] data) {
        if(name==null||name.isBlank()||name.length()>120||
                name.codePoints().anyMatch(code->Character.isISOControl(code)||code=='/'||code==92)) {
            throw new InvalidFile(400,"El nombre del documento no es válido.");
        }
        if(data.length==0||data.length>2*1024*1024)throw new InvalidFile(400,"Usa archivos de hasta 2 MiB.");
        String type;
        if(startsWith(data,0x25,0x50,0x44,0x46,0x2d))type="application/pdf";
        else if(startsWith(data,0x89,0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a))type="image/png";
        else if(startsWith(data,0xff,0xd8,0xff))type="image/jpeg";
        else throw new InvalidFile(415,"Adjunta un PDF, PNG o JPEG.");
        String filename=name.strip(),lower=filename.toLowerCase(Locale.ROOT);
        boolean matches=switch(type) {
            case "application/pdf"->lower.endsWith(".pdf");
            case "image/png"->lower.endsWith(".png");
            case "image/jpeg"->lower.endsWith(".jpg")||lower.endsWith(".jpeg");
            default->false;
        };
        if(!matches)throw new InvalidFile(415,"La extensión no coincide con el contenido del documento.");
        return new CheckedFile(filename,type,data);
    }

    private static boolean startsWith(byte[] data,int... signature) {
        if(data.length<signature.length)return false;
        for(int index=0;index<signature.length;index++) {
            if(Byte.toUnsignedInt(data[index])!=signature[index])return false;
        }
        return true;
    }
}
