package com.dealsnap;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Application entry point.
 *
 * @SpringBootApplication is a convenience annotation that combines:
 *   - @Configuration       (this class can define Spring beans)
 *   - @EnableAutoConfiguration (let Spring Boot auto-configure things like Tomcat, Jackson)
 *   - @ComponentScan       (scan this package and sub-packages for @Component, @Service, etc.)
 *
 * When main() runs, Spring Boot:
 *   1. Starts the embedded Tomcat server on the configured port
 *   2. Scans all classes in com.dealsnap.*
 *   3. Wires up all @Service, @RestController, @Configuration beans
 *   4. Serves static files from src/main/resources/static/ automatically
 */
@SpringBootApplication
public class DealSnapApplication {

    public static void main(String[] args) {
        SpringApplication.run(DealSnapApplication.class, args);
    }
}