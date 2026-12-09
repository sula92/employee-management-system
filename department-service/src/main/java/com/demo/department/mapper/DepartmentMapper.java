package com.demo.department.mapper;

import com.demo.department.dto.request.DepartmentRequestDTO;
import com.demo.department.dto.response.DepartmentResponseDTO;
import com.demo.department.entity.Department;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Component;

@Component
public class DepartmentMapper {
    private final ModelMapper mapper;

    public DepartmentMapper(ModelMapper mapper) {
        this.mapper = mapper;
        mapper.createTypeMap(DepartmentRequestDTO.class, Department.class).setConverter(context -> {
            Department department = new Department();
            updateEntity(context.getSource(), department);
            return department;
        });
        mapper.createTypeMap(Department.class, DepartmentResponseDTO.class).setConverter(context -> {
            Department department = context.getSource();
            return new DepartmentResponseDTO(department.getId(), department.getDepartmentName(),
                    department.getDepartmentCode(), department.getDescription(),
                    department.getCreatedAt(), department.getUpdatedAt());
        });
    }

    public Department toEntity(DepartmentRequestDTO request) {
        return mapper.map(request, Department.class);
    }

    public void updateEntity(DepartmentRequestDTO request, Department department) {
        department.setDepartmentName(request.departmentName());
        department.setDepartmentCode(request.departmentCode());
        department.setDescription(request.description());
    }

    public DepartmentResponseDTO toResponse(Department department) {
        return mapper.map(department, DepartmentResponseDTO.class);
    }
}
