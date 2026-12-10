package com.vetmanager.notifications;
import java.util.concurrent.Executor;import org.springframework.context.annotation.*;import org.springframework.scheduling.annotation.EnableAsync;import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
@Configuration @Profile("mysql") @EnableAsync
class NotificationConfiguration {
 @Bean("notificationExecutor") Executor executor(){var executor=new ThreadPoolTaskExecutor();executor.setCorePoolSize(1);executor.setMaxPoolSize(1);executor.setQueueCapacity(1);executor.setThreadNamePrefix("notifications-");executor.setWaitForTasksToCompleteOnShutdown(true);executor.setAwaitTerminationSeconds(20);return executor;}
}
