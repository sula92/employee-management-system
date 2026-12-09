package com.demo.department.client;

import com.demo.department.exception.DownstreamUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Component
@RequiredArgsConstructor
public class EmployeePresenceClient {
    private final RestTemplate employeeRestTemplate;
    private final CircuitBreakerFactory<?, ?> breakers;

    public boolean hasEmployees(Long departmentId) {
        log.info("Checking employee references for department id={}", departmentId);
        return breakers.create("employeePresence").run(() -> {
            Boolean result = employeeRestTemplate.getForObject(
                    "http://employee-service/api/employees/department/{id}/exists", Boolean.class, departmentId);
            if (result == null) {
                throw new IllegalStateException("Employee Service returned an empty response");
            }
            return result;
        }, ex -> {
            log.warn("Employee presence check unavailable departmentId={} cause={}", departmentId,
                    ex.getClass().getSimpleName());
            throw new DownstreamUnavailableException("Employee presence check unavailable", ex);
        });
    }
}
