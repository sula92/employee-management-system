package com.demo.department.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class CircuitBreakerLogging {
    public CircuitBreakerLogging(CircuitBreakerRegistry registry) {
        registry.getEventPublisher().onEntryAdded(event -> observe(event.getAddedEntry()));
        registry.getAllCircuitBreakers().forEach(this::observe);
    }

    private void observe(CircuitBreaker breaker) {
        breaker.getEventPublisher().onStateTransition(event ->
                log.info("Circuit breaker {} state {}", breaker.getName(), event.getStateTransition()));
    }
}
