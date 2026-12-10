package com.vetmanager.notifications;
public interface NotificationEmailSender {
 String readiness();
 void send(long notificationId,String recipient,String subject,String body);
 final class Failure extends RuntimeException {
  public final String code;public final boolean retryable,uncertain;
  public Failure(String code,boolean retryable,boolean uncertain){super(code);this.code=code;this.retryable=retryable;this.uncertain=uncertain;}
 }
}
