package com.demo.employee.dto.response;

public record EmployeeDepartmentResponseDTO(EmployeeResponseDTO employee, DepartmentResponseDTO department,
                                            String communicationClient, String message, int status) {}
