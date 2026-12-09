package com.demo.employee.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.demo.employee.entity.Employee;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.cloud.discovery.enabled=false"})
@EnabledIfEnvironmentVariable(named = "RUN_POSTGRES_TESTS", matches = "true")
@Transactional
class EmployeeRepositoryPostgresTest {
    @Autowired
    private EmployeeRepository repository;

    @Test
    void persistsEmployeeAndQueriesDepartment() {
        Employee employee = new Employee();
        employee.setFirstName("Test");
        employee.setLastName("Person");
        employee.setEmail(UUID.randomUUID() + "@example.test");
        employee.setDepartmentId(1L);
        Employee saved = repository.saveAndFlush(employee);
        assertNotNull(saved.getId());
        assertNotNull(saved.getCreatedAt());
        assertTrue(repository.existsByEmail(saved.getEmail()));
        assertTrue(repository.existsByDepartmentId(1L));
        assertEquals(saved.getId(), repository.findByEmail(saved.getEmail()).orElseThrow().getId());
    }
}
