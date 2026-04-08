package com.nexus.service;

import com.nexus.repository.ResearchTaskRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TaskHeartbeatService {

    private final ResearchTaskRepository researchTaskRepository;
    private final TaskEventService taskEventService;
    private final SseEmitterService sseEmitterService;

    public TaskHeartbeatService(
            ResearchTaskRepository researchTaskRepository,
            TaskEventService taskEventService,
            SseEmitterService sseEmitterService
    ) {
        this.researchTaskRepository = researchTaskRepository;
        this.taskEventService = taskEventService;
        this.sseEmitterService = sseEmitterService;
    }

    @Scheduled(fixedDelayString = "${app.sse.heartbeat-millis:25000}")
    public void publishHeartbeats() {
        sseEmitterService.activeTaskIds().forEach(taskId -> researchTaskRepository.findById(taskId)
                .ifPresent(taskEventService::publishHeartbeat));
    }
}
