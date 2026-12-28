package com.sakshi.flashsale.config;

import java.util.concurrent.ThreadPoolExecutor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.support.ContextPropagatingTaskDecorator;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

// Own config class, so @WebMvcTest slices don't start async proxies
@Configuration
@EnableAsync
public class AsyncConfig implements AsyncConfigurer {

    public static final String NOTIFICATION_EXECUTOR = "notificationExecutor";

    private static final Logger log = LoggerFactory.getLogger(AsyncConfig.class);

    // Bounded on purpose: a slow email provider must not create unlimited threads or an unlimited queue
    @Bean(name = NOTIFICATION_EXECUTOR)
    public ThreadPoolTaskExecutor notificationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);                 // threads kept ready
        executor.setQueueCapacity(100);              // extra tasks wait here first...
        executor.setMaxPoolSize(4);                  // ...threads grow to 4 only when the queue is full
        executor.setThreadNamePrefix("notify-");
        // Copies the request's trace context onto the notify- thread, so the email log keeps the same traceId
        executor.setTaskDecorator(new ContextPropagatingTaskDecorator());
        // Pool and queue full: run on the caller's thread, so the email is late but never lost
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);     // on deploy, finish queued emails...
        executor.setAwaitTerminationSeconds(20);                 // ...but wait at most 20 seconds
        return executor;
    }

    // A void @Async method has no caller left to throw to; without this its exception would vanish
    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return (exception, method, params) -> log.error("Async method {} failed", method.getName(), exception);
    }
}