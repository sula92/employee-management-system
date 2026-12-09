package com.demo.department.service;

import com.demo.department.dto.request.DepartmentRequestDTO;
import com.demo.department.dto.response.DepartmentResponseDTO;
import com.demo.department.dto.response.EmployeePageResponseDTO;
import java.util.concurrent.CompletionStage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface DepartmentService {
    DepartmentResponseDTO createDepartment(DepartmentRequestDTO request);
    DepartmentResponseDTO getDepartmentById(Long id);
    CompletionStage<EmployeePageResponseDTO> getEmployeesByDepartmentId(Long id, Pageable pageable);
    Page<DepartmentResponseDTO> getAllDepartments(Pageable pageable);
    DepartmentResponseDTO updateDepartment(Long id, DepartmentRequestDTO request);
    void deleteDepartment(Long id);
    Page<DepartmentResponseDTO> searchDepartments(String name, Pageable pageable);
}
