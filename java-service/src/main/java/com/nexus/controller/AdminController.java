package com.nexus.controller;

import com.nexus.dto.AdminHealthResponse;
import com.nexus.service.HealthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final HealthService healthService;

    public AdminController(HealthService healthService) {
        this.healthService = healthService;
    }

    @GetMapping("/health")
    public AdminHealthResponse health() {
        return healthService.adminHealth();
    }
}
