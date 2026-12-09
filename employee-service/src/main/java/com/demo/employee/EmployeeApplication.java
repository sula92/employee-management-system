package com.demo.employee;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication // Enables Spring Boot auto-configuration and component scanning.
@EnableFeignClients // Finds and creates implementations for @FeignClient interfaces.
public class EmployeeApplication {
    public static void main(String[] args) {
        SpringApplication.run(EmployeeApplication.class, args); // Starts Employee Service.
    }
}
