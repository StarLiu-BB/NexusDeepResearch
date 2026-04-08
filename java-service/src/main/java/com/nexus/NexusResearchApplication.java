package com.nexus;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class NexusResearchApplication {

    public static void main(String[] args) {
        SpringApplication.run(NexusResearchApplication.class, args);
    }
}
