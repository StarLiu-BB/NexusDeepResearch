package com.nexus.service;

import com.nexus.entity.ResearchReport;
import com.nexus.entity.ResearchTask;
import com.nexus.entity.ResearchTaskStatus;
import com.nexus.entity.TaskEventType;
import com.nexus.entity.TaskPhase;
import com.nexus.repository.ResearchTaskRepository;
import com.nexus.service.internal.PreparedResearch;
import com.nexus.service.internal.TaskCancelledException;
import com.nexus.service.internal.TaskTimeoutException;
import com.nexus.service.internal.WorkflowResult;
import java.time.Duration;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AsyncResearchService {

    private static final Logger log = LoggerFactory.getLogger(AsyncResearchService.class);

    private final ResearchTaskRepository researchTaskRepository;
    private final TaskEventService taskEventService;
    private final ResearchWorkflowService researchWorkflowService;
    private final ResearchReportService researchReportService;
    private final long timeoutSeconds;

    public AsyncResearchService(
            ResearchTaskRepository researchTaskRepository,
            TaskEventService taskEventService,
            ResearchWorkflowService researchWorkflowService,
            ResearchReportService researchReportService,
            @Value("${app.task.timeout-seconds:600}") long timeoutSeconds
    ) {
        this.researchTaskRepository = researchTaskRepository;
        this.taskEventService = taskEventService;
        this.researchWorkflowService = researchWorkflowService;
        this.researchReportService = researchReportService;
        this.timeoutSeconds = timeoutSeconds;
    }

    @Async("agentExecutor")
    @Transactional
    public void executeResearch(String taskId) {
        try {
            ResearchTask task = loadTask(taskId);
            ensureNotCanceled(task);
            transition(task, ResearchTaskStatus.RUNNING, TaskPhase.RUNNING, 5, "研究任务开始执行");
            PreparedResearch preparedResearch = retrieveEvidence(task);
            ensureReadyForNextPhase(taskId);
            transition(task, ResearchTaskStatus.ANALYZING, TaskPhase.ANALYZING, 60, "证据收集完成，开始结构化分析");
            WorkflowResult workflowResult = researchWorkflowService.buildReport(task.getTopic(), preparedResearch);
            ensureReadyForNextPhase(taskId);
            transition(task, ResearchTaskStatus.GENERATING_REPORT, TaskPhase.GENERATING_REPORT, 85, "分析完成，开始生成最终报告");
            ResearchReport report = researchReportService.saveReport(task, workflowResult);
            task.setReportId(report.getId());
            task.setReport(report.getMarkdown());
            task.setStatus(ResearchTaskStatus.COMPLETED);
            task.setPhase(TaskPhase.COMPLETED);
            task.setProgress(100);
            task.setCompletedAt(LocalDateTime.now());
            task.setUpdatedAt(LocalDateTime.now());
            researchTaskRepository.save(task);
            taskEventService.record(task, TaskEventType.COMPLETED, "研究报告已生成完成", java.util.Map.of("reportId", report.getId()));
        } catch (TaskCancelledException exception) {
            log.info("Research task {} cancelled", taskId);
        } catch (TaskTimeoutException exception) {
            markFailed(taskId, ResearchTaskStatus.TIMEOUT, "TASK_TIMEOUT", exception.getMessage());
        } catch (Exception exception) {
            markFailed(taskId, ResearchTaskStatus.FAILED, "TASK_FAILED", sanitize(exception));
            log.error("Research task {} failed", taskId, exception);
        }
    }

    private PreparedResearch retrieveEvidence(ResearchTask task) {
        transition(task, ResearchTaskStatus.RETRIEVING, TaskPhase.RETRIEVING, 20, "开始检索知识库与联网来源");
        PreparedResearch preparedResearch = researchWorkflowService.prepareResearch(task.getTopic(), task.getKbId());
        ensureTimeout(task);
        return preparedResearch;
    }

    private void transition(ResearchTask task, ResearchTaskStatus status, TaskPhase phase, int progress, String message) {
        task.setStatus(status);
        task.setPhase(phase);
        task.setProgress(progress);
        task.setUpdatedAt(LocalDateTime.now());
        if (task.getStartedAt() == null) {
            task.setStartedAt(LocalDateTime.now());
        }
        researchTaskRepository.save(task);
        taskEventService.record(task, TaskEventType.PROGRESS, message, java.util.Map.of());
    }

    private void ensureReadyForNextPhase(String taskId) {
        ResearchTask latest = loadTask(taskId);
        ensureNotCanceled(latest);
        ensureTimeout(latest);
    }

    private void ensureNotCanceled(ResearchTask task) {
        if (Boolean.TRUE.equals(task.getCancelRequested()) || task.getStatus() == ResearchTaskStatus.CANCELED) {
            throw new TaskCancelledException("Task was canceled");
        }
    }

    private void ensureTimeout(ResearchTask task) {
        LocalDateTime startedAt = task.getStartedAt();
        if (startedAt == null) {
            return;
        }
        long elapsedSeconds = Duration.between(startedAt, LocalDateTime.now()).getSeconds();
        if (elapsedSeconds > timeoutSeconds) {
            throw new TaskTimeoutException("Research task exceeded timeout of " + timeoutSeconds + " seconds");
        }
    }

    private void markFailed(String taskId, ResearchTaskStatus status, String errorCode, String message) {
        ResearchTask task = loadTask(taskId);
        if (task.getStatus() == ResearchTaskStatus.CANCELED) {
            return;
        }
        task.setStatus(status);
        task.setPhase(status == ResearchTaskStatus.TIMEOUT ? TaskPhase.TIMEOUT : TaskPhase.FAILED);
        task.setProgress(100);
        task.setErrorCode(errorCode);
        task.setErrorMessage(message);
        task.setCompletedAt(LocalDateTime.now());
        task.setUpdatedAt(LocalDateTime.now());
        researchTaskRepository.save(task);
        taskEventService.record(task, TaskEventType.ERROR, message, java.util.Map.of("errorCode", errorCode));
    }

    private ResearchTask loadTask(String taskId) {
        return researchTaskRepository.findById(taskId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Research task not found"));
    }

    private String sanitize(Exception exception) {
        return exception.getMessage() == null || exception.getMessage().isBlank()
                ? "Unknown error"
                : exception.getMessage().replaceAll("\\s+", " ").trim();
    }
}
