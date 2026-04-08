package com.nexus.controller;

import com.nexus.auth.AuthenticatedUser;
import com.nexus.auth.CurrentUserService;
import com.nexus.dto.CreateResearchTaskRequest;
import com.nexus.dto.CreateResearchTaskResponse;
import com.nexus.dto.ReportCitationResponse;
import com.nexus.dto.ResearchTaskResponse;
import com.nexus.dto.TaskEventResponse;
import com.nexus.entity.ResearchTask;
import com.nexus.service.RateLimitService;
import com.nexus.service.ResearchReportService;
import com.nexus.service.ResearchTaskService;
import com.nexus.service.SseEmitterService;
import com.nexus.service.TaskEventService;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/tasks")
public class TaskController {

    private final ResearchTaskService researchTaskService;
    private final SseEmitterService sseEmitterService;
    private final TaskEventService taskEventService;
    private final ResearchReportService researchReportService;
    private final RateLimitService rateLimitService;
    private final CurrentUserService currentUserService;

    public TaskController(
            ResearchTaskService researchTaskService,
            SseEmitterService sseEmitterService,
            TaskEventService taskEventService,
            ResearchReportService researchReportService,
            RateLimitService rateLimitService,
            CurrentUserService currentUserService
    ) {
        this.researchTaskService = researchTaskService;
        this.sseEmitterService = sseEmitterService;
        this.taskEventService = taskEventService;
        this.researchReportService = researchReportService;
        this.rateLimitService = rateLimitService;
        this.currentUserService = currentUserService;
    }

    @PostMapping
    public CreateResearchTaskResponse createTask(@RequestBody CreateResearchTaskRequest request) {
        AuthenticatedUser user = currentUserService.requireUser();
        rateLimitService.checkTaskCreationAllowed(user.userId());
        ResearchTask task = researchTaskService.createTask(request.topic(), request.kbId(), user);
        return new CreateResearchTaskResponse(
                task.getId(),
                task.getStatus().name(),
                task.getPhase().name(),
                task.getProgress(),
                task.getCreatedAt(),
                "/api/v1/tasks/" + task.getId() + "/stream",
                task.getTraceId()
        );
    }

    @GetMapping("/{id}/stream")
    public SseEmitter streamTask(
            @PathVariable String id,
            @RequestHeader(value = "Last-Event-ID", required = false) String lastEventId
    ) {
        AuthenticatedUser user = currentUserService.requireUser();
        ResearchTask task = researchTaskService.getTaskOrThrow(id, user);
        Long parsedLastEventId = lastEventId == null || lastEventId.isBlank() ? null : Long.valueOf(lastEventId);
        List<TaskEventResponse> backlog = taskEventService.list(id, parsedLastEventId);
        TaskEventResponse snapshot = backlog.isEmpty() ? taskEventService.snapshotEvent(task, "已建立实时连接") : null;
        return sseEmitterService.createEmitter(id, backlog, snapshot);
    }

    @GetMapping("/{id}")
    public ResearchTaskResponse getTask(@PathVariable String id) {
        return researchTaskService.toResponse(researchTaskService.getTaskOrThrow(id, currentUserService.requireUser()));
    }

    @GetMapping
    public Page<ResearchTaskResponse> listTasks(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return researchTaskService.listTasks(currentUserService.requireUser(), pageable, status, keyword)
                .map(researchTaskService::toResponse);
    }

    @PostMapping("/{id}/cancel")
    public ResearchTaskResponse cancelTask(@PathVariable String id) {
        return researchTaskService.toResponse(researchTaskService.cancelTask(id, currentUserService.requireUser()));
    }

    @PostMapping("/{id}/retry")
    public ResearchTaskResponse retryTask(@PathVariable String id) {
        return researchTaskService.toResponse(researchTaskService.retryTask(id, currentUserService.requireUser()));
    }

    @GetMapping("/{id}/events")
    public List<TaskEventResponse> listEvents(@PathVariable String id, @RequestParam(required = false) Long afterEventId) {
        researchTaskService.getTaskOrThrow(id, currentUserService.requireUser());
        return taskEventService.list(id, afterEventId);
    }

    @GetMapping("/{id}/citations")
    public List<ReportCitationResponse> listCitations(@PathVariable String id) {
        researchTaskService.getTaskOrThrow(id, currentUserService.requireUser());
        return researchReportService.listCitations(id);
    }
}
