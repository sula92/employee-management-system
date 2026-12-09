package com.demo.department.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.demo.department.entity.Department;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.cloud.discovery.enabled=false"})
@EnabledIfEnvironmentVariable(named = "RUN_POSTGRES_TESTS", matches = "true")
@Transactional
class DepartmentRepositoryPostgresTest {
    @Autowired
    private DepartmentRepository repository;

    @Test
    void persistsAndFindsDepartment() {
        String unique = UUID.randomUUID().toString();
        Department department = new Department();
        department.setDepartmentName("Test " + unique);
        department.setDepartmentCode(unique);
        Department saved = repository.saveAndFlush(department);
        assertNotNull(saved.getId());
        assertNotNull(saved.getCreatedAt());
        assertTrue(repository.existsByDepartmentName(department.getDepartmentName()));
        assertEquals(saved.getId(), repository.findByDepartmentCode(unique).orElseThrow().getId());
    }
}
