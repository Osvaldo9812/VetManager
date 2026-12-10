package com.vetmanager.notifications;
import java.time.*;import org.junit.jupiter.api.Test;import static org.assertj.core.api.Assertions.*;
class NotificationTemplatesTest {
 @Test void rendersClinicTimeWithoutClinicalDataOrExpressions(){var at=Instant.parse("2026-01-02T05:30:00Z");assertThat(NotificationTemplates.render("{clinic}: {date} {time}","Clínica",at,ZoneId.of("America/Mexico_City"))).isEqualTo("Clínica: 2026-01-01 23:30");}
 @Test void rejectsUnknownPlaceholdersAndHeaderInjection(){assertThatThrownBy(()->NotificationTemplates.validate("Hola\r\nBcc: x","Texto")).isInstanceOf(NotificationError.class);assertThatThrownBy(()->NotificationTemplates.validate("Hola","{diagnosis}")).isInstanceOf(NotificationError.class);assertThatThrownBy(()->NotificationTemplates.validate("Hola","{clinic")).isInstanceOf(NotificationError.class);}
 @Test void clinicValuesAreNotRecursivelyInterpreted(){assertThat(NotificationTemplates.render("{clinic}","Clínica {time}",Instant.now(),ZoneOffset.UTC)).isEqualTo("Clínica {time}");}
 @Test void whatsAppPortCannotSimulateDelivery(){var adapter=new DisabledWhatsAppAdapter();assertThat(adapter.readiness()).isEqualTo("WHATSAPP_NOT_IMPLEMENTED");assertThatThrownBy(()->adapter.send(new WhatsAppBusinessPort.TemplateMessage("1","+525500000000","recordatorio","es_MX",java.util.List.of()))).isInstanceOf(NotificationError.class);}
 @Test void boundedBackoff(){assertThat(NotificationWorker.backoff(1)).isEqualTo(60);assertThat(NotificationWorker.backoff(2)).isEqualTo(300);}
}
