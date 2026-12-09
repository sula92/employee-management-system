package com.demo.eureka;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;

@SpringBootApplication // Enables Spring Boot auto-configuration and component scanning.
@EnableEurekaServer // Starts this application as a Eureka service registry.
public class EurekaServerApplication {
    public static void main(String[] args) {
        SpringApplication.run(EurekaServerApplication.class, args); // Starts the Eureka server.
    }
}
