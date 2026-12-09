package com.triage.config;

import java.util.concurrent.Executor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * A bounded pool for background work. The default Spring executor is unbounded,
 * which turns a burst of traffic into unbounded thread creation; here a burst
 * queues instead, and a full queue pushes the work back onto the calling thread
 * rather than dropping it.
 */
@Configuration
public class AsyncConfig {

    @Bean(name = "triageExecutor")
    public Executor triageExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(16);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("triage-");
        executor.setRejectedExecutionHandler(
                new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
}
