package com.demo.department.exception;

public class DepartmentInUseException extends RuntimeException {
    public DepartmentInUseException(String message) { super(message); }
}
