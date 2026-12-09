package com.demo.department.dto.response;

import java.time.LocalDateTime;

public record DepartmentResponseDTO(Long id, String departmentName, String departmentCode,
                                    String description, LocalDateTime createdAt, LocalDateTime updatedAt) {}
