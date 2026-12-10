package com.vetmanager.notifications;
import java.util.List;
/** Extension contract only. No Graph API request is performed by this phase. */
public interface WhatsAppBusinessPort {
 record TemplateMessage(String notificationId,String recipientE164,String approvedTemplateName,String language,List<String> bodyParameters){}
 record Acceptance(String providerMessageId){}
 String readiness();
 Acceptance send(TemplateMessage message);
}
