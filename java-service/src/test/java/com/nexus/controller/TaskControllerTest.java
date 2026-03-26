package com.nexus.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nexus.entity.ResearchTask;
import com.nexus.entity.ResearchTaskStatus;
import com.nexus.exception.GlobalExceptionHandler;
import com.nexus.exception.TooManyRequestsException;
import com.nexus.service.RateLimitService;
import com.nexus.service.ResearchTaskService;
import com.nexus.service.SseEmitterService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class TaskControllerTest {

    @Test
    void shouldCreateResearchTask() throws Exception {
        ResearchTaskService researchTaskService = new ResearchTaskService(null, null, null, null, null) {
            @Override
            public ResearchTask createTask(String topic, String kbId, String userId) {
                ResearchTask task = new ResearchTask();
                task.setId("task-123");
                task.setStatus(ResearchTaskStatus.PENDING);
                return task;
            }
        };
        RateLimitService rateLimitService = new RateLimitService(null) {
            @Override
            public void checkTaskCreationAllowed(String userId) {
            }
        };

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                new TaskController(researchTaskService, new SseEmitterService(), rateLimitService)
        ).setControllerAdvice(new GlobalExceptionHandler()).build();

        mockMvc.perform(post("/api/v1/tasks")
                        .header("X-User-Id", "user-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "topic": "测试研究主题",
                                  "kbId": "kb-1"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskId").value("task-123"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void shouldGetResearchTaskDetail() throws Exception {
        ResearchTaskService researchTaskService = new ResearchTaskService(null, null, null, null, null) {
            @Override
            public ResearchTask getTaskOrThrow(String taskId) {
                ResearchTask task = new ResearchTask();
                task.setId(taskId);
                task.setTopic("AI regulation");
                task.setKbId("kb-1");
                task.setUserId("user-1");
                task.setStatus(ResearchTaskStatus.COMPLETED);
                task.setReport("## 执行摘要\n测试");
                task.setCreatedAt(LocalDateTime.of(2026, 3, 25, 10, 0));
                task.setUpdatedAt(LocalDateTime.of(2026, 3, 25, 10, 5));
                return task;
            }

            @Override
            public Page<ResearchTask> listTasks(Pageable pageable) {
                return new PageImpl<>(List.of());
            }
        };
        RateLimitService rateLimitService = new RateLimitService(null) {
            @Override
            public void checkTaskCreationAllowed(String userId) {
            }
        };

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                new TaskController(researchTaskService, new SseEmitterService(), rateLimitService)
        ).setControllerAdvice(new GlobalExceptionHandler()).build();

        mockMvc.perform(get("/api/v1/tasks/task-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskId").value("task-1"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.report").value("## 执行摘要\n测试"));
    }

    @Test
    void shouldReturn429WhenRateLimitExceeded() throws Exception {
        ResearchTaskService researchTaskService = new ResearchTaskService(null, null, null, null, null);
        RateLimitService rateLimitService = new RateLimitService(null) {
            @Override
            public void checkTaskCreationAllowed(String userId) {
                throw new TooManyRequestsException("请求过于频繁，请1分钟后重试");
            }
        };

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                new TaskController(researchTaskService, new SseEmitterService(), rateLimitService)
        ).setControllerAdvice(new GlobalExceptionHandler()).build();

        mockMvc.perform(post("/api/v1/tasks")
                        .header("X-User-Id", "user-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "topic": "测试研究主题",
                                  "kbId": "kb-1"
                                }
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error").value("请求过于频繁，请1分钟后重试"));
    }
}
