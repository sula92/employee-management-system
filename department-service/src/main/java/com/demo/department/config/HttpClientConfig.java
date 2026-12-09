package com.demo.department.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

@Configuration
public class HttpClientConfig {
    @Bean
    @LoadBalanced
    RestTemplate employeeRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(3000);
        return new RestTemplate(factory);
    }

    @Bean(name = "employeeLookupExecutor", defaultCandidate = false) // Keep this pool separate from Boot's default executor.
    ThreadPoolTaskExecutor employeeLookupExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor(); // Create a bounded worker pool.
        executor.setCorePoolSize(20); // Allow workers to reach the bulkhead before rejecting work.
        executor.setMaxPoolSize(20); // Prevent unbounded thread creation.
        executor.setQueueCapacity(0); // Do not run stale queued requests after their deadlines.
        executor.setThreadNamePrefix("employee-lookup-"); // Make worker threads identifiable in diagnostics.
        return executor; // Spring initializes and shuts down the executor.
    }
}
