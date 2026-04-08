package com.nexus.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nexus.auth.AuthenticatedUser;
import com.nexus.auth.CurrentUserService;
import com.nexus.dto.CreateKnowledgeBaseResponse;
import com.nexus.entity.UserRole;
import com.nexus.service.KnowledgeBaseService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class DocumentControllerTest {

    private static final AuthenticatedUser TEST_USER = new AuthenticatedUser("user-1", "user1", "User One", UserRole.USER);

    @Test
    void shouldCreateKnowledgeBase() throws Exception {
        KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
        CurrentUserService currentUserService = mock(CurrentUserService.class);
        when(currentUserService.requireUser()).thenReturn(TEST_USER);
        when(knowledgeBaseService.createKnowledgeBase(any(), eq(TEST_USER)))
                .thenReturn(new CreateKnowledgeBaseResponse("kb-123", "AI Research", LocalDateTime.of(2026, 4, 1, 10, 0)));

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new DocumentController(knowledgeBaseService, currentUserService)).build();

        mockMvc.perform(post("/api/v1/knowledge-bases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "AI Research"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kbId").value("kb-123"))
                .andExpect(jsonPath("$.name").value("AI Research"));
    }

    @Test
    void shouldDeleteDocument() throws Exception {
        KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
        CurrentUserService currentUserService = mock(CurrentUserService.class);
        when(currentUserService.requireUser()).thenReturn(TEST_USER);

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new DocumentController(knowledgeBaseService, currentUserService)).build();

        mockMvc.perform(delete("/api/v1/knowledge-bases/kb-1/docs/doc-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"));

        verify(knowledgeBaseService).deleteDocument("kb-1", "doc-1", TEST_USER);
    }
}
