package com.scopepilot.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration
@EnableAsync
public class AgentExecutionConfig {

    @Bean(name = "agentRunExecutor")
    public Executor agentRunExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("scopepilot-run-");
        executor.initialize();
        return executor;
    }

    @Bean(name = "agentToolExecutor", destroyMethod = "shutdownNow")
    public ExecutorService agentToolExecutor() {
        return Executors.newFixedThreadPool(8, Thread.ofPlatform().name("scopepilot-tool-", 0).factory());
    }

    @Bean
    public AgentExecutionProperties agentExecutionProperties(
            @Value("${scopepilot.agent.step-timeout-ms:5000}") long stepTimeoutMs) {
        return new AgentExecutionProperties(stepTimeoutMs);
    }

    public record AgentExecutionProperties(long stepTimeoutMs) {
        public AgentExecutionProperties {
            if (stepTimeoutMs <= 0) {
                throw new IllegalArgumentException("scopepilot.agent.step-timeout-ms must be positive");
            }
        }
    }
}
