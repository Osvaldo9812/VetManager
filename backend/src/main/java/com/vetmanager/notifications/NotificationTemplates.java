package com.vetmanager.notifications;
import java.time.*;import java.time.format.DateTimeFormatter;import java.util.*;import java.util.regex.*;
final class NotificationTemplates {
 private static final Pattern TOKEN=Pattern.compile("\\{([^{}]+)}");
 static void validate(String subject,String body){
  if(subject.contains("\r")||subject.contains("\n"))throw new NotificationError(422,"El asunto no admite saltos de línea.");
  for(String text:List.of(subject,body)){var m=TOKEN.matcher(text);while(m.find())if(!Set.of("clinic","date","time").contains(m.group(1)))throw new NotificationError(422,"Solo se admiten {clinic}, {date} y {time}.");
   if(TOKEN.matcher(text).replaceAll("").contains("{")||TOKEN.matcher(text).replaceAll("").contains("}"))throw new NotificationError(422,"Revisa los marcadores de la plantilla.");}
 }
 static String render(String template,String clinic,Instant instant,ZoneId zone){var local=instant.atZone(zone);var values=Map.of("clinic",clinic,"date",local.toLocalDate().toString(),"time",local.format(DateTimeFormatter.ofPattern("HH:mm")));var match=TOKEN.matcher(template);var output=new StringBuffer();while(match.find())match.appendReplacement(output,Matcher.quoteReplacement(values.getOrDefault(match.group(1),match.group())));match.appendTail(output);return output.toString();}
 static String title(NotificationModels.Kind kind){return switch(kind){case APPOINTMENT->"Recordatorio de cita";case VACCINE->"Vacuna próxima";case DEWORMING->"Desparasitación próxima";case FOLLOW_UP->"Seguimiento clínico";case HOSPITALIZATION->"Revisión de hospitalización";case LOW_STOCK->"Existencias bajo mínimo";case EXPIRY->"Caducidad de productos";};}
}
