package com.demo.employee.repository;

import com.demo.employee.entity.Employee;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {
    Optional<Employee> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByDepartmentId(Long departmentId);
    Page<Employee> findByDepartmentId(Long departmentId, Pageable pageable);
    Page<Employee> findByLastNameContainingIgnoreCase(String lastName, Pageable pageable);
    Page<Employee> findBySalaryGreaterThan(BigDecimal salary, Pageable pageable);
}
