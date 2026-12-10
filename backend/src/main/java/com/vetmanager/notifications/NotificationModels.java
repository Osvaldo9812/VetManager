package com.vetmanager.notifications;

import java.time.Instant;
import jakarta.validation.constraints.*;

public final class NotificationModels {
 private NotificationModels() {}
 public enum Kind { APPOINTMENT,VACCINE,DEWORMING,FOLLOW_UP,HOSPITALIZATION,LOW_STOCK,EXPIRY }
 public enum Channel { INTERNAL,EMAIL,WHATSAPP }
 public record Rule(Kind type,Channel channel,boolean enabled,int leadMinutes,String subject,String body,long version) {}
 public record RuleInput(boolean enabled,@Min(1) @Max(525600) int leadMinutes,@NotBlank @Size(max=160) String subject,@NotBlank @Size(max=2000) String body,@Min(0) long expectedVersion,@NotBlank @Size(max=255) String reason) {}
 public record Authorization(boolean authorized,@NotBlank @Size(max=255) String reason,String confirmation) {}
 public record Preference(Kind type,Channel channel,boolean enabled,String destination,String consent) {}
 public record PreferenceInput(boolean enabled,@Size(max=254) String destination,@NotBlank @Size(max=255) String consent) {}
 public record Action(@NotBlank @Size(max=255) String reason) {}
 public record FollowUp(@Positive long consultationId,@NotNull Instant dueAt) {}
 public record Notice(String id,String sourceId,Kind type,Channel channel,String recipient,String subject,String body,String state,int attempts,String code,Instant scheduledAt,Instant createdAt,Instant readAt) {}
 public record Source(long id,String stamp,Instant eventAt,Long owner,Long user) {}
 public record Job(long id,long branch,Kind type,Channel channel,long source,String stamp,String recipient,Long user,Long owner,String subject,String body,int attempts,Instant expires,String lock) {}
}
