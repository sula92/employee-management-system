package com.demo.employee.dto.request;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record EmployeeRequestDTO(
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotBlank @Email @Size(max = 254) String email,
        @Size(max = 150) String designation,
        @DecimalMin(value = "0.00", message = "Salary must not be negative")
        @Digits(integer = 17, fraction = 2) BigDecimal salary,
        @NotNull @Positive Long departmentId) {}
