package com.nexus.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexus.dto.TaskEventResponse;
import com.nexus.entity.ResearchTask;
import com.nexus.entity.ResearchTaskStatus;
import com.nexus.entity.TaskEvent;
import com.nexus.entity.TaskEventType;
import com.nexus.entity.TaskPhase;
import com.nexus.repository.TaskEventRepository;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TaskEventService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final TaskEventRepository taskEventRepository;
    private final ObjectMapper objectMapper;
    private final SseEmitterService sseEmitterService;

    public TaskEventService(
            TaskEventRepository taskEventRepository,
            ObjectMapper objectMapper,
            SseEmitterService sseEmitterService
    ) {
        this.taskEventRepository = taskEventRepository;
        this.objectMapper = objectMapper;
        this.sseEmitterService = sseEmitterService;
    }

    @Transactional
    public TaskEventResponse record(
            ResearchTask task,
            TaskEventType eventType,
            String message,
            Map<String, Object> data
    ) {
        TaskEvent event = new TaskEvent();
        event.setTaskId(task.getId());
        event.setEventType(eventType);
        event.setStatus(task.getStatus());
        event.setPhase(task.getPhase());
        event.setProgress(task.getProgress() == null ? 0 : task.getProgress());
        event.setMessage(message);
        event.setTraceId(task.getTraceId());
        event.setCreatedAt(LocalDateTime.now());
        event.setPayloadJson(writePayload(data));
        TaskEvent saved = taskEventRepository.save(event);
        TaskEventResponse response = toResponse(saved);
        sseEmitterService.publish(response);
        return response;
    }

    public void publishHeartbeat(ResearchTask task) {
        TaskEventResponse response = new TaskEventResponse(
                null,
                task.getId(),
                "heartbeat",
                task.getStatus().name(),
                task.getPhase().name(),
                task.getProgress() == null ? 0 : task.getProgress(),
                "heartbeat",
                task.getTraceId(),
                OffsetDateTime.now(),
                Map.of()
        );
        sseEmitterService.publish(response);
    }

    public List<TaskEventResponse> list(String taskId, Long afterEventId) {
        List<TaskEvent> events = afterEventId == null
                ? taskEventRepository.findByTaskIdOrderByIdAsc(taskId)
                : taskEventRepository.findByTaskIdAndIdGreaterThanOrderByIdAsc(taskId, afterEventId);
        return events.stream().map(this::toResponse).toList();
    }

    public TaskEventResponse snapshotEvent(ResearchTask task, String message) {
        return new TaskEventResponse(
                null,
                task.getId(),
                eventName(task.getStatus(), TaskEventType.PROGRESS),
                task.getStatus().name(),
                task.getPhase().name(),
                task.getProgress() == null ? 0 : task.getProgress(),
                message,
                task.getTraceId(),
                OffsetDateTime.now(),
                Map.of()
        );
    }

    private TaskEventResponse toResponse(TaskEvent event) {
        return new TaskEventResponse(
                event.getId(),
                event.getTaskId(),
                eventName(event.getStatus(), event.getEventType()),
                event.getStatus().name(),
                event.getPhase().name(),
                event.getProgress(),
                event.getMessage(),
                event.getTraceId(),
                event.getCreatedAt().atZone(ZoneId.systemDefault()).toOffsetDateTime(),
                readPayload(event.getPayloadJson())
        );
    }

    private String writePayload(Map<String, Object> data) {
        try {
            return data == null || data.isEmpty() ? "{}" : objectMapper.writeValueAsString(data);
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to serialize task event payload", exception);
        }
    }

    private Map<String, Object> readPayload(String payloadJson) {
        try {
            return payloadJson == null || payloadJson.isBlank() ? Map.of() : objectMapper.readValue(payloadJson, MAP_TYPE);
        } catch (Exception exception) {
            return Map.of();
        }
    }

    private String eventName(ResearchTaskStatus status, TaskEventType eventType) {
        if (eventType == TaskEventType.HEARTBEAT) {
            return "heartbeat";
        }
        if (eventType == TaskEventType.COMPLETED || status == ResearchTaskStatus.COMPLETED || status == ResearchTaskStatus.CANCELED) {
            return "completed";
        }
        if (eventType == TaskEventType.ERROR || status == ResearchTaskStatus.FAILED || status == ResearchTaskStatus.TIMEOUT) {
            return "error";
        }
        return "progress";
    }
}
