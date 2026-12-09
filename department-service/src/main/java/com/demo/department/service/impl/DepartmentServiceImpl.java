package com.demo.department.service.impl;

import com.demo.department.client.EmployeePresenceClient;
import com.demo.department.client.EmployeeLookupClient;
import com.demo.department.dto.request.DepartmentRequestDTO;
import com.demo.department.dto.response.DepartmentResponseDTO;
import com.demo.department.dto.response.EmployeePageResponseDTO;
import com.demo.department.entity.Department;
import com.demo.department.exception.DepartmentInUseException;
import com.demo.department.exception.DuplicateResourceException;
import com.demo.department.exception.ResourceNotFoundException;
import com.demo.department.mapper.DepartmentMapper;
import com.demo.department.repository.DepartmentRepository;
import com.demo.department.service.DepartmentService;
import java.util.concurrent.CompletionStage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class DepartmentServiceImpl implements DepartmentService {
    private final DepartmentRepository repository;
    private final DepartmentMapper mapper;
    private final EmployeePresenceClient employeePresence;
    private final EmployeeLookupClient employeeLookup;

    @Override
    @Transactional
    public DepartmentResponseDTO createDepartment(DepartmentRequestDTO request) {
        log.info("Creating department");
        checkUnique(request, null);
        Department department = repository.saveAndFlush(mapper.toEntity(request));
        log.info("Created department id={}", department.getId());
        return mapper.toResponse(department);
    }

    @Override
    @Transactional(readOnly = true)
    public DepartmentResponseDTO getDepartmentById(Long id) {
        return mapper.toResponse(find(id));
    }

    @Override
    public CompletionStage<EmployeePageResponseDTO> getEmployeesByDepartmentId(Long id, Pageable pageable) {
        find(id); // Reject missing departments before starting asynchronous work.
        return employeeLookup.findByDepartment(id, pageable); // Return the protected async lookup.
    }

    @Override
    @Transactional(readOnly = true)
    public Page<DepartmentResponseDTO> getAllDepartments(Pageable pageable) {
        return repository.findAll(pageable).map(mapper::toResponse);
    }

    @Override
    @Transactional
    public DepartmentResponseDTO updateDepartment(Long id, DepartmentRequestDTO request) {
        log.info("Updating department id={}", id);
        Department department = find(id);
        checkUnique(request, department);
        mapper.updateEntity(request, department);
        DepartmentResponseDTO response = mapper.toResponse(repository.saveAndFlush(department));
        log.info("Updated department id={}", id);
        return response;
    }

    @Override
    @Transactional
    public void deleteDepartment(Long id) {
        log.info("Deleting department id={}", id);
        Department department = find(id);
        if (employeePresence.hasEmployees(id)) {
            throw new DepartmentInUseException("Department has associated employees");
        }
        repository.delete(department);
        repository.flush();
        log.info("Deleted department id={}", id);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<DepartmentResponseDTO> searchDepartments(String name, Pageable pageable) {
        return repository.findByDepartmentNameContainingIgnoreCase(name, pageable).map(mapper::toResponse);
    }

    private Department find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Department not found: " + id));
    }

    private void checkUnique(DepartmentRequestDTO request, Department current) {
        if ((current == null || !current.getDepartmentCode().equals(request.departmentCode()))
                && repository.existsByDepartmentCode(request.departmentCode())) {
            throw new DuplicateResourceException("Department code already exists");
        }
        if ((current == null || !current.getDepartmentName().equals(request.departmentName()))
                && repository.existsByDepartmentName(request.departmentName())) {
            throw new DuplicateResourceException("Department name already exists");
        }
    }
}
