package com.vetmanager.config;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
/** Ends the explicit bootstrap job only after all startup runners have completed successfully. */
@Component @Profile("container-task")
class ContainerTaskLifecycle {
 @EventListener(ApplicationReadyEvent.class)
 void completed(ApplicationReadyEvent event){System.exit(SpringApplication.exit(event.getApplicationContext()));}
}
