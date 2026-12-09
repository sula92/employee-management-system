package com.demo.department.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DepartmentRequestDTO(
        @NotBlank @Size(max = 150) String departmentName,
        @NotBlank @Size(max = 50) String departmentCode,
        @Size(max = 500) String description) {}
