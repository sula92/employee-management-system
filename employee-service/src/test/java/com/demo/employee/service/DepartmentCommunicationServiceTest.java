package com.demo.employee.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import com.demo.employee.client.DepartmentFeignClient;
import com.demo.employee.dto.response.DepartmentResponseDTO;
import com.demo.employee.dto.response.EmployeeResponseDTO;
import java.util.function.Function;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

class DepartmentCommunicationServiceTest {
    private static final String URL = "http://department-service/api/departments/2";
    private static final String JSON = "{\"id\":2,\"departmentName\":\"Engineering\",\"departmentCode\":\"ENG\"}";
    private final EmployeeService employees = mock(EmployeeService.class);
    private final DepartmentFeignClient feign = mock(DepartmentFeignClient.class);
    private RestTemplate template;
    private MockRestServiceServer templateServer;
    private MockRestServiceServer restClientServer;
    private DepartmentCommunicationService service;

    @SuppressWarnings({"rawtypes", "unchecked"})
    @BeforeEach
    void setUp() {
        template = new RestTemplate();
        templateServer = MockRestServiceServer.bindTo(template).build();
        RestClient.Builder restClient = RestClient.builder();
        restClientServer = MockRestServiceServer.bindTo(restClient).build();
        WebClient.Builder webClient = WebClient.builder().exchangeFunction(request -> {
            assertEquals(URL, request.url().toString());
            return Mono.just(ClientResponse.create(HttpStatus.OK).header("Content-Type", "application/json").body(JSON).build());
        });
        CircuitBreakerFactory breakers = mock(CircuitBreakerFactory.class);
        CircuitBreaker breaker = mock(CircuitBreaker.class);
        when(breakers.create(anyString())).thenReturn(breaker);
        when(breaker.run(any(Supplier.class), any(Function.class))).thenAnswer(invocation -> {
            try {
                return ((Supplier<?>) invocation.getArgument(0)).get();
            } catch (RuntimeException ex) {
                return ((Function<Throwable, ?>) invocation.getArgument(1)).apply(ex);
            }
        });
        service = new DepartmentCommunicationService(template, webClient, restClient, feign, breakers, employees);
        EmployeeResponseDTO employee = new EmployeeResponseDTO(1L, null, null, null, null, null, 2L, null, null);
        when(employees.getEmployeeById(1L)).thenReturn(employee);
    }

    @Test
    void allClientsCallSameDepartmentEndpoint() {
        templateServer.expect(requestTo(URL)).andRespond(withSuccess(JSON, MediaType.APPLICATION_JSON));
        restClientServer.expect(requestTo(URL)).andRespond(withSuccess(JSON, MediaType.APPLICATION_JSON));
        when(feign.findById(2L)).thenReturn(new DepartmentResponseDTO(2L, "Engineering", "ENG", null, null, null));
        assertEquals(2L, service.callUsingRestTemplate(1L).department().id());
        assertEquals(2L, service.callUsingWebClient(1L).department().id());
        assertEquals(2L, service.callUsingFeign(1L).department().id());
        assertEquals(2L, service.callUsingRestClient(1L).department().id());
        templateServer.verify();
        restClientServer.verify();
        verify(feign).findById(2L);
    }

    @Test
    void downstreamFailureReturnsExplicitFallback() {
        when(feign.findById(2L)).thenThrow(new IllegalStateException("connection failed"));
        var result = service.callUsingFeign(1L);
        assertEquals(503, result.status());
        assertNull(result.department());
        assertEquals("Department Service unavailable", result.message());
    }

    @Test
    void missingDepartmentIsNotMisreportedAsAnOutage() {
        templateServer.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        var result = service.callUsingRestTemplate(1L);
        assertEquals(404, result.status());
        assertEquals("Department not found", result.message());
        templateServer.verify();
    }
}
