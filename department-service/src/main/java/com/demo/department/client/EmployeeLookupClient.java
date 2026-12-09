package com.demo.department.client;

import com.demo.department.dto.response.EmployeePageResponseDTO;
import com.demo.department.exception.DownstreamUnavailableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeoutException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

@Component
public class EmployeeLookupClient {
    private final EmployeeLookupWorker worker; // Keep blocking calls in a separately proxied bean.
    private final Executor employeeLookupExecutor; // Bound the threads used for blocking HTTP.

    public EmployeeLookupClient(EmployeeLookupWorker worker,
            @Qualifier("employeeLookupExecutor") Executor employeeLookupExecutor) {
        this.worker = worker; // Delegate to the proxied bulkhead and retry worker.
        this.employeeLookupExecutor = employeeLookupExecutor; // Use only the dedicated lookup pool.
    }

    /*
    public EmployeePageResponseDTO findByDepartment(Long departmentId, Pageable pageable) {
        UriComponentsBuilder uri = UriComponentsBuilder
                .fromUriString("http://employee-service/api/employees/department/{id}")
                .queryParam("page", pageable.getPageNumber())
                .queryParam("size", pageable.getPageSize());
        pageable.getSort().forEach(order -> uri.queryParam("sort",
                order.getProperty() + "," + order.getDirection().name().toLowerCase(Locale.ROOT)
                        + (order.isIgnoreCase() ? ",ignorecase" : "")));
        URI target = uri.buildAndExpand(departmentId).encode().toUri();

        ResponseEntity<EmployeePageResponseDTO> response = breakers.create("employeeLookup").run(() -> {
            try {
                ResponseEntity<EmployeePageResponseDTO> result =
                        employeeRestTemplate.getForEntity(target, EmployeePageResponseDTO.class);
                if (result.getBody() == null || !result.getBody().hasPageMetadata()) {
                    throw new IllegalStateException("Employee Service returned an invalid page");
                }
                return result;
            } catch (HttpClientErrorException ex) {
                log.warn("Employee lookup rejected departmentId={} status={}", departmentId, ex.getStatusCode());
                return ResponseEntity.status(ex.getStatusCode()).build();
            }
        }, ex -> {
            log.warn("Employee lookup unavailable departmentId={} cause={}", departmentId,
                    ex.getClass().getSimpleName());
            throw new DownstreamUnavailableException("Employee lookup unavailable", ex);
        });
        if (response.getStatusCode().is4xxClientError()) {
            throw new HttpClientErrorException(response.getStatusCode());
        }
        return response.getBody();
    }
    */

    @RateLimiter(name = "employeeLookup") // Reject requests above the configured rate.
    @CircuitBreaker(name = "employeeLookup", fallbackMethod = "employeeLookupFallback") // Protect against outages.
    @TimeLimiter(name = "employeeLookup") // Limit how long the caller waits for the full operation.
    public CompletionStage<EmployeePageResponseDTO> findByDepartment(Long departmentId, Pageable pageable) {
        return CompletableFuture.supplyAsync( // Run blocking HTTP away from the servlet thread.
                () -> worker.findByDepartment(departmentId, pageable), employeeLookupExecutor); // Use the bounded executor.
    }

    private CompletionStage<EmployeePageResponseDTO> employeeLookupFallback(Long departmentId, Pageable pageable,
            HttpServerErrorException ex) {
        return CompletableFuture.failedFuture(new DownstreamUnavailableException("Employee lookup unavailable", ex)); // Report exhausted 5xx retries.
    }

    private CompletionStage<EmployeePageResponseDTO> employeeLookupFallback(Long departmentId, Pageable pageable,
            ResourceAccessException ex) {
        return CompletableFuture.failedFuture(new DownstreamUnavailableException("Employee lookup unavailable", ex)); // Report exhausted network retries.
    }

    private CompletionStage<EmployeePageResponseDTO> employeeLookupFallback(Long departmentId, Pageable pageable,
            CallNotPermittedException ex) {
        return CompletableFuture.failedFuture(new DownstreamUnavailableException("Employee lookup unavailable", ex)); // Report an open circuit.
    }

    private CompletionStage<EmployeePageResponseDTO> employeeLookupFallback(Long departmentId, Pageable pageable,
            TimeoutException ex) {
        return CompletableFuture.failedFuture(new DownstreamUnavailableException("Employee lookup timed out", ex)); // Report an expired deadline.
    }
}
