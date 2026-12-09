package com.demo.department.mapper;

import static org.junit.jupiter.api.Assertions.*;

import com.demo.department.dto.request.DepartmentRequestDTO;
import com.demo.department.dto.response.DepartmentResponseDTO;
import com.demo.department.entity.Department;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;

class DepartmentMapperTest {
    private final DepartmentMapper mapper = new DepartmentMapper(new ModelMapper());

    @Test
    void mapsEveryRecordComponentAndPreservesEntityMetadataOnUpdate() {
        DepartmentRequestDTO request = new DepartmentRequestDTO("Engineering", "ENG", "Develops software");
        Department department = mapper.toEntity(request);
        assertNull(department.getId());
        assertEquals(request.departmentName(), department.getDepartmentName());
        assertEquals(request.departmentCode(), department.getDepartmentCode());
        assertEquals(request.description(), department.getDescription());

        LocalDateTime created = LocalDateTime.of(2026, 1, 2, 3, 4);
        LocalDateTime updated = created.plusDays(1);
        department.setId(7L);
        department.setCreatedAt(created);
        department.setUpdatedAt(updated);
        department.setVersion(5L);
        mapper.updateEntity(new DepartmentRequestDTO("Operations", "OPS", null), department);
        assertEquals(7L, department.getId());
        assertEquals(5L, department.getVersion());
        assertEquals(created, department.getCreatedAt());
        assertEquals(updated, department.getUpdatedAt());
        assertEquals(new DepartmentResponseDTO(7L, "Operations", "OPS", null, created, updated),
                mapper.toResponse(department));
    }
}
