package com.vetmanager.notifications;
import org.springframework.context.annotation.Profile;import org.springframework.stereotype.Component;
/** Intentionally has no HTTP client, endpoint, credentials or synthetic message ID. */
@Component @Profile("mysql")
class DisabledWhatsAppAdapter implements WhatsAppBusinessPort {
 public String readiness(){return "WHATSAPP_NOT_IMPLEMENTED";}
 public Acceptance send(TemplateMessage message){throw new NotificationError(409,"WhatsApp está preparado como contrato; el envío no está implementado ni autorizado.");}
}
