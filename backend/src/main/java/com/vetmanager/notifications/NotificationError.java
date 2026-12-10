package com.vetmanager.notifications;
public final class NotificationError extends RuntimeException {
 public final int status;
 public NotificationError(int status,String message){super(message);this.status=status;}
}
