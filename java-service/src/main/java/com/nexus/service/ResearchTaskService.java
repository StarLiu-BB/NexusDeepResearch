package com.nexus.service;

import com.nexus.auth.AuthenticatedUser;
import com.nexus.dto.ResearchTaskResponse;
import com.nexus.entity.KnowledgeBase;
import com.nexus.entity.ResearchTask;
import com.nexus.entity.ResearchTaskStatus;
import com.nexus.entity.TaskEventType;
import com.nexus.entity.TaskPhase;
import com.nexus.repository.KnowledgeBaseRepository;
import com.nexus.repository.ResearchTaskRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class ResearchTaskService {

    private final ResearchTaskRepository researchTaskRepository;
    private final KnowledgeBaseRepository knowledgeBaseRepository;
    private final TaskEventService taskEventService;
    private final ObjectProvider<AsyncResearchService> asyncResearchServiceProvider;

    public ResearchTaskService(
            ResearchTaskRepository researchTaskRepository,
            KnowledgeBaseRepository knowledgeBaseRepository,
            TaskEventService taskEventService,
            ObjectProvider<AsyncResearchService> asyncResearchServiceProvider
    ) {
        this.researchTaskRepository = researchTaskRepository;
        this.knowledgeBaseRepository = knowledgeBaseRepository;
        this.taskEventService = taskEventService;
        this.asyncResearchServiceProvider = asyncResearchServiceProvider;
    }

    @Transactional
    public ResearchTask createTask(String topic, String kbId, AuthenticatedUser user) {
        String normalizedTopic = normalizeRequired(topic, "Topic must not be blank");
        String normalizedKbId = normalizeOptional(kbId);
        validateKnowledgeBaseAccess(normalizedKbId, user);

        ResearchTask task = new ResearchTask();
        LocalDateTime now = LocalDateTime.now();
        task.setId(UUID.randomUUID().toString());
        task.setTopic(normalizedTopic);
        task.setKbId(normalizedKbId);
        task.setUserId(user.userId());
        task.setStatus(ResearchTaskStatus.PENDING);
        task.setPhase(TaskPhase.PENDING);
        task.setProgress(0);
        task.setTraceId(UUID.randomUUID().toString());
        task.setRetryCount(0);
        task.setCancelRequested(false);
        task.setCreatedAt(now);
        task.setUpdatedAt(now);
        researchTaskRepository.save(task);
        taskEventService.record(task, TaskEventType.PROGRESS, "研究任务已创建，等待调度执行", java.util.Map.of());
        asyncResearchServiceProvider.getObject().executeResearch(task.getId());
        return task;
    }

    public ResearchTask getTaskOrThrow(String taskId, AuthenticatedUser user) {
        ResearchTask task = researchTaskRepository.findById(taskId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Research task not found"));
        if (!user.isAdmin() && !task.getUserId().equals(user.userId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Task access denied");
        }
        return task;
    }

    public Page<ResearchTask> listTasks(AuthenticatedUser user, Pageable pageable, String status, String keyword) {
        Specification<ResearchTask> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!user.isAdmin()) {
                predicates.add(cb.equal(root.get("userId"), user.userId()));
            }
            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(root.get("status"), ResearchTaskStatus.valueOf(status.trim().toUpperCase())));
            }
            if (StringUtils.hasText(keyword)) {
                predicates.add(cb.like(root.get("topic"), "%" + keyword.trim() + "%"));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return researchTaskRepository.findAll(specification, pageable);
    }

    @Transactional
    public ResearchTask cancelTask(String taskId, AuthenticatedUser user) {
        ResearchTask task = getTaskOrThrow(taskId, user);
        if (isTerminal(task.getStatus())) {
            return task;
        }
        task.setCancelRequested(true);
        task.setStatus(ResearchTaskStatus.CANCELED);
        task.setPhase(TaskPhase.CANCELED);
        task.setProgress(100);
        task.setCompletedAt(LocalDateTime.now());
        task.setUpdatedAt(LocalDateTime.now());
        researchTaskRepository.save(task);
        taskEventService.record(task, TaskEventType.COMPLETED, "研究任务已取消", java.util.Map.of());
        return task;
    }

    @Transactional
    public ResearchTask retryTask(String taskId, AuthenticatedUser user) {
        ResearchTask task = getTaskOrThrow(taskId, user);
        if (!(task.getStatus() == ResearchTaskStatus.FAILED
                || task.getStatus() == ResearchTaskStatus.TIMEOUT
                || task.getStatus() == ResearchTaskStatus.CANCELED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only failed, timeout, or canceled tasks can be retried");
        }
        task.setStatus(ResearchTaskStatus.RETRYING);
        task.setPhase(TaskPhase.RETRYING);
        task.setProgress(0);
        task.setErrorCode(null);
        task.setErrorMessage(null);
        task.setReport(null);
        task.setReportId(null);
        task.setCompletedAt(null);
        task.setStartedAt(null);
        task.setCancelRequested(false);
        task.setRetryCount(Optional.ofNullable(task.getRetryCount()).orElse(0) + 1);
        task.setTraceId(UUID.randomUUID().toString());
        task.setUpdatedAt(LocalDateTime.now());
        researchTaskRepository.save(task);
        taskEventService.record(task, TaskEventType.PROGRESS, "研究任务已重新进入执行队列", java.util.Map.of());
        asyncResearchServiceProvider.getObject().executeResearch(task.getId());
        return task;
    }

    public ResearchTaskResponse toResponse(ResearchTask task) {
        return new ResearchTaskResponse(
                task.getId(),
                task.getTopic(),
                task.getKbId(),
                task.getUserId(),
                task.getStatus().name(),
                task.getPhase().name(),
                task.getProgress() == null ? 0 : task.getProgress(),
                task.getTraceId(),
                task.getErrorCode(),
                task.getErrorMessage(),
                task.getReportId(),
                task.getReport(),
                task.getRetryCount() == null ? 0 : task.getRetryCount(),
                Boolean.TRUE.equals(task.getCancelRequested()),
                task.getCreatedAt(),
                task.getUpdatedAt(),
                task.getStartedAt(),
                task.getCompletedAt()
        );
    }

    private void validateKnowledgeBaseAccess(String kbId, AuthenticatedUser user) {
        if (!StringUtils.hasText(kbId)) {
            return;
        }
        KnowledgeBase knowledgeBase = knowledgeBaseRepository.findById(kbId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Knowledge base not found"));
        if (!user.isAdmin() && !knowledgeBase.getUserId().equals(user.userId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Knowledge base access denied");
        }
    }

    private boolean isTerminal(ResearchTaskStatus status) {
        return status == ResearchTaskStatus.COMPLETED
                || status == ResearchTaskStatus.FAILED
                || status == ResearchTaskStatus.TIMEOUT
                || status == ResearchTaskStatus.CANCELED;
    }

    private String normalizeRequired(String value, String message) {
        String normalized = normalizeOptional(value);
        if (!StringUtils.hasText(normalized)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
        }
        return normalized;
    }

    private String normalizeOptional(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
