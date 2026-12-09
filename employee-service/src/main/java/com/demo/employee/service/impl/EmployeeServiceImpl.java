package com.demo.employee.service.impl;

import com.demo.employee.client.DepartmentFeignClient;
import com.demo.employee.dto.request.EmployeeRequestDTO;
import com.demo.employee.dto.response.DepartmentResponseDTO;
import com.demo.employee.dto.response.EmployeeResponseDTO;
import com.demo.employee.entity.Employee;
import com.demo.employee.exception.DownstreamUnavailableException;
import com.demo.employee.exception.DuplicateResourceException;
import com.demo.employee.exception.InvalidRequestException;
import com.demo.employee.exception.ResourceNotFoundException;
import com.demo.employee.mapper.EmployeeMapper;
import com.demo.employee.repository.EmployeeRepository;
import com.demo.employee.service.EmployeeService;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmployeeServiceImpl implements EmployeeService {
    private final EmployeeRepository repository;
    private final EmployeeMapper mapper;
    private final DepartmentFeignClient departmentClient;
    private final CircuitBreakerFactory<?, ?> breakers;

    @Override
    @Transactional
    public EmployeeResponseDTO createEmployee(EmployeeRequestDTO request) {
        log.info("Creating employee");
        if (repository.existsByEmail(request.email())) {
            throw new DuplicateResourceException("Employee email already exists");
        }
        validateDepartment(request.departmentId());
        Employee employee = repository.saveAndFlush(mapper.toEntity(request));
        log.info("Created employee id={}", employee.getId());
        return mapper.toResponse(employee);
    }

    @Override
    @Transactional(readOnly = true)
    public EmployeeResponseDTO getEmployeeById(Long id) {
        return mapper.toResponse(find(id));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<EmployeeResponseDTO> getAllEmployees(Pageable pageable) {
        return repository.findAll(pageable).map(mapper::toResponse);
    }

    @Override
    @Transactional
    public EmployeeResponseDTO updateEmployee(Long id, EmployeeRequestDTO request) {
        log.info("Updating employee id={}", id);
        Employee employee = find(id);
        if (!employee.getEmail().equals(request.email()) && repository.existsByEmail(request.email())) {
            throw new DuplicateResourceException("Employee email already exists");
        }
        validateDepartment(request.departmentId());
        mapper.updateEntity(request, employee);
        EmployeeResponseDTO response = mapper.toResponse(repository.saveAndFlush(employee));
        log.info("Updated employee id={}", id);
        return response;
    }

    @Override
    @Transactional
    public void deleteEmployee(Long id) {
        log.info("Deleting employee id={}", id);
        repository.delete(find(id));
        repository.flush();
        log.info("Deleted employee id={}", id);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<EmployeeResponseDTO> getEmployeesByDepartmentId(Long departmentId, Pageable pageable) {
        return repository.findByDepartmentId(departmentId, pageable).map(mapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByDepartmentId(Long departmentId) {
        return repository.existsByDepartmentId(departmentId);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<EmployeeResponseDTO> searchEmployees(String lastName, Pageable pageable) {
        return repository.findByLastNameContainingIgnoreCase(lastName, pageable).map(mapper::toResponse);
    }

    private Employee find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + id));
    }

    private void validateDepartment(Long id) {
        log.info("Validating department id={}", id);
        boolean exists = breakers.create("departmentValidation").run(() -> {
            try {
                DepartmentResponseDTO department = departmentClient.findById(id);
                if (department == null) {
                    throw new IllegalStateException("Department Service returned an empty response");
                }
                return true;
            } catch (FeignException.NotFound ex) {
                return false;
            }
        }, ex -> {
            log.warn("Department validation unavailable id={} cause={}", id, ex.getClass().getSimpleName());
            throw new DownstreamUnavailableException("Department validation unavailable", ex);
        });
        if (!exists) {
            throw new InvalidRequestException("Department does not exist: " + id);
        }
    }
}
