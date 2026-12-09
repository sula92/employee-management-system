package com.demo.employee.mapper;

import com.demo.employee.dto.request.EmployeeRequestDTO;
import com.demo.employee.dto.response.EmployeeResponseDTO;
import com.demo.employee.entity.Employee;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Component;

@Component
public class EmployeeMapper {
    private final ModelMapper mapper;

    public EmployeeMapper(ModelMapper mapper) {
        this.mapper = mapper;
        mapper.createTypeMap(EmployeeRequestDTO.class, Employee.class).setConverter(context -> {
            Employee employee = new Employee();
            updateEntity(context.getSource(), employee);
            return employee;
        });
        mapper.createTypeMap(Employee.class, EmployeeResponseDTO.class).setConverter(context -> {
            Employee employee = context.getSource();
            return new EmployeeResponseDTO(employee.getId(), employee.getFirstName(), employee.getLastName(),
                    employee.getEmail(), employee.getDesignation(), employee.getSalary(), employee.getDepartmentId(),
                    employee.getCreatedAt(), employee.getUpdatedAt());
        });
    }

    public Employee toEntity(EmployeeRequestDTO request) {
        return mapper.map(request, Employee.class);
    }

    public void updateEntity(EmployeeRequestDTO request, Employee employee) {
        employee.setFirstName(request.firstName());
        employee.setLastName(request.lastName());
        employee.setEmail(request.email());
        employee.setDesignation(request.designation());
        employee.setSalary(request.salary());
        employee.setDepartmentId(request.departmentId());
    }

    public EmployeeResponseDTO toResponse(Employee employee) {
        return mapper.map(employee, EmployeeResponseDTO.class);
    }
}
