package com.nexus.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nexus.auth.AuthenticatedUser;
import com.nexus.auth.CurrentUserService;
import com.nexus.dto.ResearchTaskResponse;
import com.nexus.entity.ResearchTask;
import com.nexus.entity.ResearchTaskStatus;
import com.nexus.entity.TaskPhase;
import com.nexus.entity.UserRole;
import com.nexus.exception.GlobalExceptionHandler;
import com.nexus.exception.TooManyRequestsException;
import com.nexus.service.RateLimitService;
import com.nexus.service.ResearchReportService;
import com.nexus.service.ResearchTaskService;
import com.nexus.service.SseEmitterService;
import com.nexus.service.TaskEventService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class TaskControllerTest {

    private static final AuthenticatedUser TEST_USER = new AuthenticatedUser("user-1", "user1", "User One", UserRole.USER);

    @Test
    void shouldCreateResearchTask() throws Exception {
        ResearchTaskService researchTaskService = mock(ResearchTaskService.class);
        TaskEventService taskEventService = mock(TaskEventService.class);
        ResearchReportService researchReportService = mock(ResearchReportService.class);
        RateLimitService rateLimitService = mock(RateLimitService.class);
        CurrentUserService currentUserService = mock(CurrentUserService.class);
        when(currentUserService.requireUser()).thenReturn(TEST_USER);

        ResearchTask task = new ResearchTask();
        task.setId("task-123");
        task.setStatus(ResearchTaskStatus.PENDING);
        task.setPhase(TaskPhase.PENDING);
        task.setProgress(0);
        task.setCreatedAt(LocalDateTime.of(2026, 4, 1, 9, 0));
        task.setTraceId("trace-123");
        when(researchTaskService.createTask("测试研究主题", "kb-1", TEST_USER)).thenReturn(task);

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new TaskController(
                researchTaskService,
                new SseEmitterService(300_000),
                taskEventService,
                researchReportService,
                rateLimitService,
                currentUserService
        )).setControllerAdvice(new GlobalExceptionHandler()).build();

        mockMvc.perform(post("/api/v1/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "topic": "测试研究主题",
                                  "kbId": "kb-1"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskId").value("task-123"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.traceId").value("trace-123"));
    }

    @Test
    void shouldGetResearchTaskDetail() throws Exception {
        ResearchTaskService researchTaskService = mock(ResearchTaskService.class);
        TaskEventService taskEventService = mock(TaskEventService.class);
        ResearchReportService researchReportService = mock(ResearchReportService.class);
        RateLimitService rateLimitService = mock(RateLimitService.class);
        CurrentUserService currentUserService = mock(CurrentUserService.class);
        when(currentUserService.requireUser()).thenReturn(TEST_USER);

        ResearchTask task = new ResearchTask();
        task.setId("task-1");
        when(researchTaskService.getTaskOrThrow("task-1", TEST_USER)).thenReturn(task);
        when(researchTaskService.toResponse(task)).thenReturn(new ResearchTaskResponse(
                "task-1",
                "AI regulation",
                "kb-1",
                "user-1",
                "COMPLETED",
                "COMPLETED",
                100,
                "trace-1",
                null,
                null,
                "report-1",
                "## 执行摘要\n测试",
                0,
                false,
                LocalDateTime.of(2026, 3, 25, 10, 0),
                LocalDateTime.of(2026, 3, 25, 10, 5),
                LocalDateTime.of(2026, 3, 25, 10, 1),
                LocalDateTime.of(2026, 3, 25, 10, 5)
        ));

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new TaskController(
                researchTaskService,
                new SseEmitterService(300_000),
                taskEventService,
                researchReportService,
                rateLimitService,
                currentUserService
        )).setControllerAdvice(new GlobalExceptionHandler()).build();

        mockMvc.perform(get("/api/v1/tasks/task-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskId").value("task-1"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.report").value("## 执行摘要\n测试"));
    }

    @Test
    void shouldReturn429WhenRateLimitExceeded() throws Exception {
        ResearchTaskService researchTaskService = mock(ResearchTaskService.class);
        TaskEventService taskEventService = mock(TaskEventService.class);
        ResearchReportService researchReportService = mock(ResearchReportService.class);
        RateLimitService rateLimitService = mock(RateLimitService.class);
        CurrentUserService currentUserService = mock(CurrentUserService.class);
        when(currentUserService.requireUser()).thenReturn(TEST_USER);
        org.mockito.Mockito.doThrow(new TooManyRequestsException("请求过于频繁，请1分钟后重试"))
                .when(rateLimitService).checkTaskCreationAllowed(TEST_USER.userId());

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new TaskController(
                researchTaskService,
                new SseEmitterService(300_000),
                taskEventService,
                researchReportService,
                rateLimitService,
                currentUserService
        )).setControllerAdvice(new GlobalExceptionHandler()).build();

        mockMvc.perform(post("/api/v1/tasks")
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
