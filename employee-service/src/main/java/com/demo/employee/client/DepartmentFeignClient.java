package com.demo.employee.client;

import com.demo.employee.dto.response.DepartmentResponseDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

// Creates a declarative HTTP client; Eureka resolves the service name at runtime.
@FeignClient(name = "department-service")
public interface DepartmentFeignClient {

    // Maps this Java method to the same Department Service endpoint used by other clients.
    @GetMapping("/api/departments/{id}")
    DepartmentResponseDTO findById(@PathVariable("id") Long id);
}
