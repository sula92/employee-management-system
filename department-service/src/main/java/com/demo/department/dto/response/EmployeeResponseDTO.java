package com.demo.department.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record EmployeeResponseDTO(Long id, String firstName, String lastName, String email,
                                  String designation, BigDecimal salary, Long departmentId,
                                  LocalDateTime createdAt, LocalDateTime updatedAt) {}
