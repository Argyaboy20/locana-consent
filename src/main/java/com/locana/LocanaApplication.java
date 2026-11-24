package com.locana;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LocanaApplication {
    public static void main(String[] args) {
        SpringApplication.run(LocanaApplication.class, args);
    }
}
