package com.demo.employee.mapper;

import static org.junit.jupiter.api.Assertions.*;

import com.demo.employee.dto.request.EmployeeRequestDTO;
import com.demo.employee.dto.response.EmployeeResponseDTO;
import com.demo.employee.entity.Employee;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;

class EmployeeMapperTest {
    private final EmployeeMapper mapper = new EmployeeMapper(new ModelMapper());

    @Test
    void mapsEveryRecordComponentAndPreservesEntityMetadataOnUpdate() {
        EmployeeRequestDTO request = new EmployeeRequestDTO("Jane", "Doe", "jane@example.test",
                "Engineer", new BigDecimal("1234.50"), 2L);
        Employee employee = mapper.toEntity(request);
        assertNull(employee.getId());
        assertEquals(request.firstName(), employee.getFirstName());
        assertEquals(request.lastName(), employee.getLastName());
        assertEquals(request.email(), employee.getEmail());
        assertEquals(request.designation(), employee.getDesignation());
        assertEquals(request.salary(), employee.getSalary());
        assertEquals(request.departmentId(), employee.getDepartmentId());

        LocalDateTime created = LocalDateTime.of(2026, 1, 2, 3, 4);
        LocalDateTime updated = created.plusDays(1);
        employee.setId(7L);
        employee.setCreatedAt(created);
        employee.setUpdatedAt(updated);
        employee.setVersion(5L);
        mapper.updateEntity(new EmployeeRequestDTO("New", "Name", "new@example.test", null, null, 3L), employee);
        assertEquals(7L, employee.getId());
        assertEquals(5L, employee.getVersion());
        assertEquals(created, employee.getCreatedAt());
        assertEquals(updated, employee.getUpdatedAt());
        assertNull(employee.getDesignation());
        assertNull(employee.getSalary());
        assertEquals(new EmployeeResponseDTO(7L, "New", "Name", "new@example.test", null, null, 3L, created, updated),
                mapper.toResponse(employee));
    }
}
