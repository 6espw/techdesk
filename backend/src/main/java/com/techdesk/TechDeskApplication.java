package com.techdesk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the TechDesk backend.
 *
 * <p>Feature packages (for example {@code com.techdesk.health}) live below this package
 * so that Spring's component scanning finds them automatically.
 */
@SpringBootApplication
public class TechDeskApplication {

    public static void main(String[] args) {
        SpringApplication.run(TechDeskApplication.class, args);
    }
}
