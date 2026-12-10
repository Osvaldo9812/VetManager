package com.vetmanager.notifications;

import java.net.ConnectException;import java.util.Properties;
import jakarta.mail.internet.InternetAddress;
import org.springframework.beans.factory.annotation.Value;import org.springframework.context.annotation.Profile;
import org.springframework.mail.*;import org.springframework.mail.javamail.JavaMailSenderImpl;import org.springframework.stereotype.Component;

@Component @Profile("mysql")
class SmtpNotificationSender implements NotificationEmailSender {
 private final JavaMailSenderImpl sender=new JavaMailSenderImpl();private final String from;private final boolean configured;
 SmtpNotificationSender(@Value("${vet.notifications.smtp-host:}")String host,@Value("${vet.notifications.smtp-port:587}")int port,
  @Value("${vet.notifications.smtp-user:}")String user,@Value("${vet.notifications.smtp-password:}")String password,@Value("${vet.notifications.smtp-from:}")String from){
  this.from=from;boolean valid=false;try{new InternetAddress(from,true).validate();valid=!from.contains("\r")&&!from.contains("\n");}catch(Exception ignored){}
  configured=!host.isBlank()&&!user.isBlank()&&!password.isBlank()&&valid&&port>0&&port<65536;
  sender.setHost(host);sender.setPort(port);sender.setUsername(user);sender.setPassword(password);sender.setDefaultEncoding("UTF-8");
  Properties options=sender.getJavaMailProperties();options.setProperty("mail.smtp.auth","true");options.setProperty("mail.smtp.starttls.enable","true");options.setProperty("mail.smtp.starttls.required","true");options.setProperty("mail.smtp.ssl.checkserveridentity","true");options.setProperty("mail.smtp.connectiontimeout","5000");options.setProperty("mail.smtp.timeout","5000");options.setProperty("mail.smtp.writetimeout","5000");options.setProperty("mail.debug","false");
 }
 public String readiness(){return configured?"CONFIGURED_NOT_TESTED":"SMTP_NOT_CONFIGURED";}
 public void send(long id,String recipient,String subject,String body){if(!configured)throw new Failure("SMTP_NOT_CONFIGURED",false,false);
  try{var message=sender.createMimeMessage();message.setFrom(new InternetAddress(from,true));message.setRecipient(jakarta.mail.Message.RecipientType.TO,new InternetAddress(recipient,true));message.setSubject(subject,"UTF-8");message.setText(body,"UTF-8");message.setHeader("X-VetManager-Notification",Long.toString(id));sender.send(message);}
  catch(MailAuthenticationException e){throw new Failure("SMTP_AUTHENTICATION",false,false);}
  catch(MailParseException|jakarta.mail.MessagingException e){throw new Failure("SMTP_INVALID_MESSAGE",false,false);}
  catch(MailException e){boolean connection=false;for(Throwable cause=e;cause!=null;cause=cause.getCause())if(cause instanceof ConnectException)connection=true;throw new Failure(connection?"SMTP_CONNECTION_REFUSED":"SMTP_RESULT_UNCERTAIN",connection,!connection);}
 }
}
