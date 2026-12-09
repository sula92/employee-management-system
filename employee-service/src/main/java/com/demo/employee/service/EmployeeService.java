package com.demo.employee.service;

import com.demo.employee.dto.request.EmployeeRequestDTO;
import com.demo.employee.dto.response.EmployeeResponseDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface EmployeeService {
    EmployeeResponseDTO createEmployee(EmployeeRequestDTO request);
    EmployeeResponseDTO getEmployeeById(Long id);
    Page<EmployeeResponseDTO> getAllEmployees(Pageable pageable);
    EmployeeResponseDTO updateEmployee(Long id, EmployeeRequestDTO request);
    void deleteEmployee(Long id);
    Page<EmployeeResponseDTO> getEmployeesByDepartmentId(Long departmentId, Pageable pageable);
    boolean existsByDepartmentId(Long departmentId);
    Page<EmployeeResponseDTO> searchEmployees(String lastName, Pageable pageable);
}
