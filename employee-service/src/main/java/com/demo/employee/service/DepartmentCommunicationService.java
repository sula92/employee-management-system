package com.demo.employee.service;

import com.demo.employee.client.DepartmentFeignClient;
import com.demo.employee.dto.response.DepartmentResponseDTO;
import com.demo.employee.dto.response.EmployeeDepartmentResponseDTO;
import com.demo.employee.dto.response.EmployeeResponseDTO;
import feign.FeignException;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

@Slf4j
@Service
public class DepartmentCommunicationService {
    private static final String DEPARTMENT_URL = "http://department-service/api/departments/{id}";
    private final RestTemplate restTemplate;
    private final WebClient webClient;
    private final RestClient restClient;
    private final DepartmentFeignClient feignClient;
    private final CircuitBreakerFactory<?, ?> breakers;
    private final EmployeeService employees;

    public DepartmentCommunicationService(RestTemplate restTemplate, WebClient.Builder webClient,
            RestClient.Builder restClient, DepartmentFeignClient feignClient,
            CircuitBreakerFactory<?, ?> breakers, EmployeeService employees) {
        this.restTemplate = restTemplate;
        this.webClient = webClient.build();
        this.restClient = restClient.build();
        this.feignClient = feignClient;
        this.breakers = breakers;
        this.employees = employees;
    }

    public EmployeeDepartmentResponseDTO callUsingRestTemplate(Long id) {
        return call(id, "restTemplate", departmentId ->
                restTemplate.getForObject(DEPARTMENT_URL, DepartmentResponseDTO.class, departmentId));
    }

    public EmployeeDepartmentResponseDTO callUsingWebClient(Long id) {
        return call(id, "webClient", departmentId -> webClient.get().uri(DEPARTMENT_URL, departmentId)
                .retrieve().bodyToMono(DepartmentResponseDTO.class).block());
    }

    public EmployeeDepartmentResponseDTO callUsingFeign(Long id) {
        return call(id, "feignClient", feignClient::findById);
    }

    public EmployeeDepartmentResponseDTO callUsingRestClient(Long id) {
        return call(id, "restClient", departmentId -> restClient.get().uri(DEPARTMENT_URL, departmentId)
                .retrieve().body(DepartmentResponseDTO.class));
    }

    private EmployeeDepartmentResponseDTO call(Long id, String client,
            Function<Long, DepartmentResponseDTO> downstream) {
        EmployeeResponseDTO employee = employees.getEmployeeById(id);
        log.info("Calling Department Service client={} departmentId={}", client, employee.departmentId());
        return breakers.create(client).run(() -> {
            try {
                DepartmentResponseDTO department = downstream.apply(employee.departmentId());
                if (department == null) {
                    throw new IllegalStateException("Department Service returned an empty response");
                }
                return new EmployeeDepartmentResponseDTO(employee, department, client, null, 200);
            } catch (HttpClientErrorException ex) {
                return clientError(employee, client, ex.getStatusCode().value());
            } catch (WebClientResponseException ex) {
                if (ex.getStatusCode().is4xxClientError()) {
                    return clientError(employee, client, ex.getStatusCode().value());
                }
                throw ex;
            } catch (FeignException ex) {
                if (ex.status() >= 400 && ex.status() < 500) {
                    return clientError(employee, client, ex.status());
                }
                throw ex;
            }
        }, ex -> {
            log.warn("Department Service call failed client={} employeeId={} cause={}", client, id,
                    ex.getClass().getSimpleName());
            return new EmployeeDepartmentResponseDTO(employee, null, client, "Department Service unavailable", 503);
        });
    }

    private EmployeeDepartmentResponseDTO clientError(EmployeeResponseDTO employee, String client, int downstreamStatus) {
        log.warn("Department Service rejected request client={} status={}", client, downstreamStatus);
        int status = downstreamStatus == 404 ? 404 : 400;
        String message = status == 404 ? "Department not found" : "Department Service rejected the request";
        return new EmployeeDepartmentResponseDTO(employee, null, client, message, status);
    }
}
