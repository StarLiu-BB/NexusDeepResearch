package com.nexus.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.nexus.dto.HealthResponse;
import com.nexus.service.HealthService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class HealthControllerTest {

    @Test
    void shouldReturnHealthStatus() throws Exception {
        HealthService healthService = mock(HealthService.class);
        when(healthService.javaHealth()).thenReturn(new HealthResponse("ok", "configured", "java-service"));

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new HealthController(healthService)).build();

        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.llm").value("configured"));
    }
}
