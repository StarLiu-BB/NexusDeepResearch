package com.nexus.service;

import com.nexus.agent.OrchestratorAgent;
import com.nexus.agent.ResearchTaskContextHolder;
import com.nexus.entity.ResearchTask;
import com.nexus.entity.ResearchTaskStatus;
import com.nexus.repository.KnowledgeBaseRepository;
import com.nexus.repository.ResearchTaskRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ResearchTaskService {

    private static final Logger log = LoggerFactory.getLogger(ResearchTaskService.class);

    private final ResearchTaskRepository researchTaskRepository;
    private final KnowledgeBaseRepository knowledgeBaseRepository;
    private final OrchestratorAgent orchestratorAgent;
    private final SseEmitterService sseEmitterService;
    private final ObjectProvider<ResearchTaskService> selfProvider;

    public ResearchTaskService(
            ResearchTaskRepository researchTaskRepository,
            KnowledgeBaseRepository knowledgeBaseRepository,
            OrchestratorAgent orchestratorAgent,
            SseEmitterService sseEmitterService,
            ObjectProvider<ResearchTaskService> selfProvider
    ) {
        this.researchTaskRepository = researchTaskRepository;
        this.knowledgeBaseRepository = knowledgeBaseRepository;
        this.orchestratorAgent = orchestratorAgent;
        this.sseEmitterService = sseEmitterService;
        this.selfProvider = selfProvider;
    }

    @Transactional
    public ResearchTask createTask(String topic, String kbId, String userId) {
        String normalizedTopic = normalizeRequired(topic, "Topic must not be blank");
        String normalizedKbId = normalizeOptional(kbId);
        if (normalizedKbId != null && !knowledgeBaseRepository.existsById(normalizedKbId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Knowledge base not found");
        }

        ResearchTask task = new ResearchTask();
        LocalDateTime now = LocalDateTime.now();
        task.setId(UUID.randomUUID().toString());
        task.setTopic(normalizedTopic);
        task.setKbId(normalizedKbId);
        task.setUserId(normalizeOptional(userId) == null ? "demo-user" : normalizeOptional(userId));
        task.setStatus(ResearchTaskStatus.PENDING);
        task.setCreatedAt(now);
        task.setUpdatedAt(now);
        researchTaskRepository.save(task);

        dispatchAsyncExecution(task.getId());
        return task;
    }

    @Async("agentExecutor")
    public void executeResearch(String taskId) {
        try {
            ResearchTask task = researchTaskRepository.findById(taskId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Research task not found"));

            task.setStatus(ResearchTaskStatus.RUNNING);
            task.setUpdatedAt(LocalDateTime.now());
            researchTaskRepository.save(task);

            String kbId = task.getKbId() == null ? "" : task.getKbId();
            ResearchTaskContextHolder.setContext(taskId, kbId);
            String report = orchestratorAgent.research(taskId, task.getTopic(), kbId);

            task.setStatus(ResearchTaskStatus.COMPLETED);
            task.setReport(report);
            task.setUpdatedAt(LocalDateTime.now());
            researchTaskRepository.save(task);
            sseEmitterService.completeEmitter(taskId);
        } catch (Exception exception) {
            markTaskFailed(taskId, exception);
            log.error("Research task {} failed", taskId, exception);
        } finally {
            ResearchTaskContextHolder.clear();
        }
    }

    @Transactional(readOnly = true)
    public ResearchTask getTaskOrThrow(String taskId) {
        return researchTaskRepository.findById(taskId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Research task not found"));
    }

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<ResearchTask> listTasks(org.springframework.data.domain.Pageable pageable) {
        return researchTaskRepository.findAll(pageable);
    }

    private void dispatchAsyncExecution(String taskId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    selfProvider.getObject().executeResearch(taskId);
                }
            });
            return;
        }
        selfProvider.getObject().executeResearch(taskId);
    }

    private void markTaskFailed(String taskId, Exception exception) {
        Optional<ResearchTask> optionalTask = researchTaskRepository.findById(taskId);
        if (optionalTask.isEmpty()) {
            return;
        }

        ResearchTask task = optionalTask.get();
        String errorMessage = sanitizeMessage(exception);
        task.setStatus(ResearchTaskStatus.FAILED);
        task.setUpdatedAt(LocalDateTime.now());
        task.setReport("""
                ## 执行摘要
                研究任务执行失败。

                ## 错误信息
                %s
                """.formatted(errorMessage));
        researchTaskRepository.save(task);
        sseEmitterService.completeWithError(taskId, "Research task failed: " + errorMessage);
    }

    private String sanitizeMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            return "Unknown error";
        }
        return message;
    }

    private String normalizeRequired(String value, String message) {
        String normalized = normalizeOptional(value);
        if (normalized == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
        }
        return normalized;
    }

    private String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
