package com.demo.department.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.demo.department.client.EmployeePresenceClient;
import com.demo.department.client.EmployeeLookupClient;
import com.demo.department.dto.response.EmployeePageResponseDTO;
import com.demo.department.dto.request.DepartmentRequestDTO;
import com.demo.department.entity.Department;
import com.demo.department.exception.DepartmentInUseException;
import com.demo.department.exception.DuplicateResourceException;
import com.demo.department.exception.ResourceNotFoundException;
import com.demo.department.mapper.DepartmentMapper;
import com.demo.department.repository.DepartmentRepository;
import com.demo.department.service.impl.DepartmentServiceImpl;
import java.util.Optional;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.PageRequest;

class DepartmentServiceImplTest {
    private DepartmentRepository repository;
    private EmployeePresenceClient presence;
    private EmployeeLookupClient lookup;
    private DepartmentServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(DepartmentRepository.class);
        presence = mock(EmployeePresenceClient.class);
        lookup = mock(EmployeeLookupClient.class);
        service = new DepartmentServiceImpl(repository, new DepartmentMapper(new ModelMapper()), presence, lookup);
    }

    private DepartmentRequestDTO request() {
        return new DepartmentRequestDTO("Engineering", "ENG", null);
    }

    @Test
    void createsRetrievesUpdatesAndDeletes() {
        when(repository.saveAndFlush(any(Department.class))).thenAnswer(invocation -> {
            Department department = invocation.getArgument(0);
            department.setId(1L);
            return department;
        });
        assertEquals(1L, service.createDepartment(request()).id());
        Department department = new Department();
        department.setId(1L);
        department.setDepartmentName("Old");
        department.setDepartmentCode("OLD");
        when(repository.findById(1L)).thenReturn(Optional.of(department));
        assertEquals("Old", service.getDepartmentById(1L).departmentName());
        assertEquals("Engineering", service.updateDepartment(1L, request()).departmentName());
        service.deleteDepartment(1L);
        verify(repository).delete(department);
    }

    @Test
    void rejectsDuplicatesAndDeletionWithEmployees() {
        when(repository.existsByDepartmentCode("ENG")).thenReturn(true);
        assertThrows(DuplicateResourceException.class, () -> service.createDepartment(request()));
        when(repository.findById(1L)).thenReturn(Optional.of(new Department()));
        when(presence.hasEmployees(1L)).thenReturn(true);
        assertThrows(DepartmentInUseException.class, () -> service.deleteDepartment(1L));
        verify(repository, never()).delete(any());
    }

    @Test
    void looksUpEmployeesOnlyForExistingDepartment() {
        var pageable = PageRequest.of(1, 5);
        var page = new EmployeePageResponseDTO(List.of(), 1, 5, 0L, 0, 0, false, true, true);
        when(repository.findById(1L)).thenReturn(Optional.of(new Department()));
        when(lookup.findByDepartment(1L, pageable)).thenReturn(CompletableFuture.completedFuture(page));
        assertSame(page, service.getEmployeesByDepartmentId(1L, pageable).toCompletableFuture().join());
        assertThrows(ResourceNotFoundException.class, () -> service.getEmployeesByDepartmentId(2L, pageable));
        verify(lookup, never()).findByDepartment(eq(2L), any());
    }
}
