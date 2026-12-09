package com.demo.department.controller;

import com.demo.department.dto.request.DepartmentRequestDTO;
import com.demo.department.dto.response.DepartmentResponseDTO;
import com.demo.department.dto.response.EmployeePageResponseDTO;
import com.demo.department.service.DepartmentService;
import jakarta.validation.Valid;
import java.util.concurrent.CompletionStage;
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
@RequestMapping("/api/departments")
@RequiredArgsConstructor
public class DepartmentController {
    private final DepartmentService departments;

    @PostMapping
    public ResponseEntity<DepartmentResponseDTO> create(@Valid @RequestBody DepartmentRequestDTO request) {
        log.info("POST /api/departments");
        DepartmentResponseDTO result = departments.createDepartment(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(result.id()).toUri()).body(result);
    }

    @GetMapping
    public Page<DepartmentResponseDTO> all(@PageableDefault(size = 20, sort = "id") Pageable pageable) {
        log.info("GET /api/departments");
        return departments.getAllDepartments(pageable);
    }

    @GetMapping("/{id}")
    public DepartmentResponseDTO get(@PathVariable Long id) {
        log.info("GET /api/departments/{}", id);
        return departments.getDepartmentById(id);
    }

    @GetMapping("/{id}/employees")
    public CompletionStage<EmployeePageResponseDTO> employees(@PathVariable Long id,
            @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        log.info("GET /api/departments/{}/employees", id); // Record the incoming department lookup.
        return departments.getEmployeesByDepartmentId(id, pageable); // Spring MVC completes the response asynchronously.
    }

    @PutMapping("/{id}")
    public DepartmentResponseDTO update(@PathVariable Long id, @Valid @RequestBody DepartmentRequestDTO request) {
        log.info("PUT /api/departments/{}", id);
        return departments.updateDepartment(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        log.info("DELETE /api/departments/{}", id);
        departments.deleteDepartment(id);
    }

    @GetMapping("/search")
    public Page<DepartmentResponseDTO> search(@RequestParam String name,
            @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return departments.searchDepartments(name, pageable);
    }
}
