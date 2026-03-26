package com.nexus.controller;

import com.nexus.dto.CreateResearchTaskRequest;
import com.nexus.dto.CreateResearchTaskResponse;
import com.nexus.dto.ResearchTaskResponse;
import com.nexus.entity.ResearchTask;
import com.nexus.entity.ResearchTaskStatus;
import com.nexus.service.RateLimitService;
import com.nexus.service.ResearchTaskService;
import com.nexus.service.SseEmitterService;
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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/tasks")
public class TaskController {

    private final ResearchTaskService researchTaskService;
    private final SseEmitterService sseEmitterService;
    private final RateLimitService rateLimitService;

    public TaskController(
            ResearchTaskService researchTaskService,
            SseEmitterService sseEmitterService,
            RateLimitService rateLimitService
    ) {
        this.researchTaskService = researchTaskService;
        this.sseEmitterService = sseEmitterService;
        this.rateLimitService = rateLimitService;
    }

    @PostMapping
    public CreateResearchTaskResponse createTask(
            @RequestBody CreateResearchTaskRequest request,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId
    ) {
        String userId = resolveUserId(headerUserId, request.userId());
        rateLimitService.checkTaskCreationAllowed(userId);
        ResearchTask task = researchTaskService.createTask(request.topic(), request.kbId(), userId);
        return new CreateResearchTaskResponse(task.getId(), task.getStatus().name());
    }

    @GetMapping("/{id}/stream")
    public SseEmitter streamTask(@PathVariable String id) {
        ResearchTask task = researchTaskService.getTaskOrThrow(id);
        SseEmitter emitter = sseEmitterService.createEmitter(id);

        if (task.getStatus() == ResearchTaskStatus.FAILED) {
            sseEmitterService.completeWithError(id, "Research task already failed");
        } else {
            sseEmitterService.broadcast(id, statusMessage(task.getStatus()), statusPercentage(task.getStatus()));
            if (task.getStatus() == ResearchTaskStatus.COMPLETED) {
                sseEmitterService.completeEmitter(id);
            }
        }

        return emitter;
    }

    @GetMapping("/{id}")
    public ResearchTaskResponse getTask(@PathVariable String id) {
        return toResponse(researchTaskService.getTaskOrThrow(id));
    }

    @GetMapping
    public Page<ResearchTaskResponse> listTasks(
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return researchTaskService.listTasks(pageable).map(this::toResponse);
    }

    private ResearchTaskResponse toResponse(ResearchTask task) {
        return new ResearchTaskResponse(
                task.getId(),
                task.getTopic(),
                task.getKbId(),
                task.getUserId(),
                task.getStatus().name(),
                task.getReport(),
                task.getCreatedAt(),
                task.getUpdatedAt()
        );
    }

    private String statusMessage(ResearchTaskStatus status) {
        return switch (status) {
            case PENDING -> "Research task is pending";
            case RUNNING -> "Research task is running";
            case COMPLETED -> "Research task has completed";
            case FAILED -> "Research task has failed";
        };
    }

    private int statusPercentage(ResearchTaskStatus status) {
        return switch (status) {
            case PENDING -> 0;
            case RUNNING -> 10;
            case COMPLETED, FAILED -> 100;
        };
    }

    private String resolveUserId(String headerUserId, String requestUserId) {
        if (headerUserId != null && !headerUserId.isBlank()) {
            return headerUserId.trim();
        }
        if (requestUserId != null && !requestUserId.isBlank()) {
            return requestUserId.trim();
        }
        return "anonymous";
    }
}
