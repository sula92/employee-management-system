package com.demo.employee.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.demo.employee.client.DepartmentFeignClient;
import com.demo.employee.dto.request.EmployeeRequestDTO;
import com.demo.employee.dto.response.DepartmentResponseDTO;
import com.demo.employee.entity.Employee;
import com.demo.employee.exception.DuplicateResourceException;
import com.demo.employee.exception.DownstreamUnavailableException;
import com.demo.employee.exception.InvalidRequestException;
import com.demo.employee.exception.ResourceNotFoundException;
import com.demo.employee.mapper.EmployeeMapper;
import com.demo.employee.repository.EmployeeRepository;
import com.demo.employee.service.impl.EmployeeServiceImpl;
import feign.FeignException;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;

class EmployeeServiceImplTest {
    private EmployeeRepository repository;
    private DepartmentFeignClient departmentClient;
    private CircuitBreaker breaker;
    private EmployeeServiceImpl service;

    @SuppressWarnings({"rawtypes", "unchecked"})
    @BeforeEach
    void setUp() {
        repository = mock(EmployeeRepository.class);
        departmentClient = mock(DepartmentFeignClient.class);
        CircuitBreakerFactory breakers = mock(CircuitBreakerFactory.class);
        breaker = mock(CircuitBreaker.class);
        when(breakers.create(anyString())).thenReturn(breaker);
        when(breaker.run(any(Supplier.class), any(Function.class)))
                .thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(0)).get());
        service = new EmployeeServiceImpl(repository, new EmployeeMapper(new ModelMapper()), departmentClient, breakers);
    }

    private EmployeeRequestDTO request() {
        return new EmployeeRequestDTO("Alice", "Example", "alice@example.test", null, null, 1L);
    }

    private void departmentExists() {
        when(departmentClient.findById(1L)).thenReturn(new DepartmentResponseDTO(1L, "Engineering", "ENG", null, null, null));
    }

    @Test
    void createsEmployee() {
        departmentExists();
        when(repository.saveAndFlush(any(Employee.class))).thenAnswer(invocation -> {
            Employee employee = invocation.getArgument(0);
            assertNull(employee.getId());
            employee.setId(7L);
            return employee;
        });
        assertEquals(7L, service.createEmployee(request()).id());
        verify(repository).saveAndFlush(any(Employee.class));
    }

    @Test
    void retrievesAndUpdatesEmployee() {
        departmentExists();
        Employee employee = new Employee();
        employee.setId(7L);
        employee.setEmail("old@example.test");
        when(repository.findById(7L)).thenReturn(Optional.of(employee));
        when(repository.saveAndFlush(employee)).thenReturn(employee);
        assertEquals(7L, service.getEmployeeById(7L).id());
        assertEquals("Alice", service.updateEmployee(7L, request()).firstName());
        assertEquals(7L, employee.getId());
    }

    @Test
    void deletesEmployeeAndReportsMissing() {
        Employee employee = new Employee();
        when(repository.findById(7L)).thenReturn(Optional.of(employee));
        service.deleteEmployee(7L);
        verify(repository).delete(employee);
        assertThrows(ResourceNotFoundException.class, () -> service.getEmployeeById(8L));
    }

    @Test
    void rejectsDuplicateAndMissingDepartment() {
        when(repository.existsByEmail(anyString())).thenReturn(true);
        assertThrows(DuplicateResourceException.class, () -> service.createEmployee(request()));
        verifyNoInteractions(departmentClient);
        when(repository.existsByEmail(anyString())).thenReturn(false);
        when(departmentClient.findById(1L)).thenThrow(mock(FeignException.NotFound.class));
        assertThrows(InvalidRequestException.class, () -> service.createEmployee(request()));
        verify(repository, never()).saveAndFlush(any());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Test
    void failsClosedWhenDepartmentServiceIsUnavailable() {
        when(departmentClient.findById(1L)).thenThrow(new IllegalStateException("unavailable"));
        when(breaker.run(any(Supplier.class), any(Function.class))).thenAnswer(invocation -> {
            try {
                return ((Supplier<?>) invocation.getArgument(0)).get();
            } catch (RuntimeException ex) {
                return ((Function<Throwable, ?>) invocation.getArgument(1)).apply(ex);
            }
        });
        assertThrows(DownstreamUnavailableException.class, () -> service.createEmployee(request()));
        verify(repository, never()).saveAndFlush(any());
    }
}
