package com.nexus.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nexus.dto.CreateKnowledgeBaseRequest;
import com.nexus.dto.CreateKnowledgeBaseResponse;
import com.nexus.service.KnowledgeBaseService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class DocumentControllerTest {

    @Test
    void shouldCreateKnowledgeBase() throws Exception {
        KnowledgeBaseService knowledgeBaseService = new KnowledgeBaseService(null, null, null) {
            @Override
            public CreateKnowledgeBaseResponse createKnowledgeBase(CreateKnowledgeBaseRequest request) {
                return new CreateKnowledgeBaseResponse("kb-123");
            }
        };

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new DocumentController(knowledgeBaseService)).build();

        mockMvc.perform(post("/api/v1/knowledge-bases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "user-1",
                                  "name": "AI Research"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kbId").value("kb-123"));
    }
}
