package com.demo.department.client;

import com.demo.department.dto.response.EmployeePageResponseDTO;
import com.demo.department.exception.DownstreamUnavailableException;
import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.retry.annotation.Retry;
import java.net.URI;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Component // Register a separate bean so Spring applies the resilience annotations.
@RequiredArgsConstructor // Inject the existing discovery-enabled HTTP client.
public class EmployeeLookupWorker {
    private final RestTemplate employeeRestTemplate; // Reuse the configured connection and read timeouts.

    @Bulkhead(name = "employeeLookup") // Hold a permit until the blocking work really finishes.
    @Retry(name = "employeeLookup") // Retry only the configured transient HTTP and network failures.
    public EmployeePageResponseDTO findByDepartment(Long departmentId, Pageable pageable) {
        UriComponentsBuilder uri = UriComponentsBuilder // Start the discovered Employee Service URL.
                .fromUriString("http://employee-service/api/employees/department/{id}") // Address the department lookup.
                .queryParam("page", pageable.getPageNumber()) // Forward the requested page.
                .queryParam("size", pageable.getPageSize()); // Forward the requested page size.
        pageable.getSort().forEach(order -> uri.queryParam("sort", // Preserve each requested sort order.
                order.getProperty() + "," + order.getDirection().name().toLowerCase(Locale.ROOT) // Encode field and direction.
                        + (order.isIgnoreCase() ? ",ignorecase" : ""))); // Preserve case-insensitive sorting.
        URI target = uri.buildAndExpand(departmentId).encode().toUri(); // Safely encode the department URL.
        EmployeePageResponseDTO result = employeeRestTemplate.getForObject(target, EmployeePageResponseDTO.class); // Fetch the page.
        if (result == null || !result.hasPageMetadata()) { // Never treat a malformed response as an empty page.
            throw new DownstreamUnavailableException("Employee Service returned an invalid page", // Report an upstream contract failure.
                    new IllegalStateException("Invalid employee page response")); // Retain a diagnostic cause.
        }
        return result; // Return the valid employee page.
    }
}
