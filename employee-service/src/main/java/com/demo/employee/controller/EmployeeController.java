package com.demo.employee.controller;

import com.demo.employee.dto.request.EmployeeRequestDTO;
import com.demo.employee.dto.response.EmployeeDepartmentResponseDTO;
import com.demo.employee.dto.response.EmployeeResponseDTO;
import com.demo.employee.service.DepartmentCommunicationService;
import com.demo.employee.service.EmployeeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Slf4j
@RestController
@RequestMapping("/api/employees")
@RequiredArgsConstructor
public class EmployeeController {
    private final EmployeeService employees;
    private final DepartmentCommunicationService communication;

    @PostMapping
    public ResponseEntity<EmployeeResponseDTO> create(@Valid @RequestBody EmployeeRequestDTO request) {
        log.info("POST /api/employees");
        EmployeeResponseDTO result = employees.createEmployee(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(result.id()).toUri()).body(result);
    }

    @GetMapping
    public Page<EmployeeResponseDTO> all(@PageableDefault(size = 20, sort = "id") Pageable pageable) {
        log.info("GET /api/employees");
        return employees.getAllEmployees(pageable);
    }

    @GetMapping("/{id}")
    public EmployeeResponseDTO get(@PathVariable Long id) {
        log.info("GET /api/employees/{}", id);
        return employees.getEmployeeById(id);
    }

    @PutMapping("/{id}")
    public EmployeeResponseDTO update(@PathVariable Long id, @Valid @RequestBody EmployeeRequestDTO request) {
        log.info("PUT /api/employees/{}", id);
        return employees.updateEmployee(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        log.info("DELETE /api/employees/{}", id);
        employees.deleteEmployee(id);
    }

    @GetMapping("/department/{departmentId}")
    public Page<EmployeeResponseDTO> byDepartment(@PathVariable Long departmentId,
            @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return employees.getEmployeesByDepartmentId(departmentId, pageable);
    }

    @GetMapping("/department/{departmentId}/exists")
    public boolean existsByDepartment(@PathVariable Long departmentId) {
        return employees.existsByDepartmentId(departmentId);
    }

    @GetMapping("/search")
    public Page<EmployeeResponseDTO> search(@RequestParam String lastName,
            @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return employees.searchEmployees(lastName, pageable);
    }

    @GetMapping("/communication/rest-template/{id}")
    public ResponseEntity<EmployeeDepartmentResponseDTO> restTemplate(@PathVariable Long id) {
        return response(communication.callUsingRestTemplate(id));
    }

    @GetMapping("/communication/web-client/{id}")
    public ResponseEntity<EmployeeDepartmentResponseDTO> webClient(@PathVariable Long id) {
        return response(communication.callUsingWebClient(id));
    }

    @GetMapping("/communication/feign/{id}")
    public ResponseEntity<EmployeeDepartmentResponseDTO> feign(@PathVariable Long id) {
        return response(communication.callUsingFeign(id));
    }

    @GetMapping("/communication/rest-client/{id}")
    public ResponseEntity<EmployeeDepartmentResponseDTO> restClient(@PathVariable Long id) {
        return response(communication.callUsingRestClient(id));
    }

    private ResponseEntity<EmployeeDepartmentResponseDTO> response(EmployeeDepartmentResponseDTO result) {
        return ResponseEntity.status(result.status()).body(result);
    }
}
