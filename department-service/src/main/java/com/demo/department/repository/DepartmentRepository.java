package com.demo.department.repository;

import com.demo.department.entity.Department;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DepartmentRepository extends JpaRepository<Department, Long> {
    Optional<Department> findByDepartmentCode(String code);
    boolean existsByDepartmentCode(String code);
    boolean existsByDepartmentName(String name);
    Page<Department> findByDepartmentNameContainingIgnoreCase(String name, Pageable pageable);
}
