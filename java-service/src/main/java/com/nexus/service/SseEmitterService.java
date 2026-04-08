package com.nexus.service;

import com.nexus.dto.TaskEventResponse;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
@Transactional(readOnly = true)
public class SseEmitterService {

    private final ConcurrentHashMap<String, CopyOnWriteArrayList<SseEmitter>> emitters = new ConcurrentHashMap<>();
    private final long timeoutMillis;

    public SseEmitterService(@Value("${app.sse.timeout-millis:300000}") long timeoutMillis) {
        this.timeoutMillis = timeoutMillis;
    }

    public SseEmitter createEmitter(String taskId, List<TaskEventResponse> backlog, TaskEventResponse snapshot) {
        SseEmitter emitter = new SseEmitter(timeoutMillis);
        emitters.computeIfAbsent(taskId, ignored -> new CopyOnWriteArrayList<>()).add(emitter);
        emitter.onCompletion(() -> remove(taskId, emitter));
        emitter.onTimeout(() -> remove(taskId, emitter));
        emitter.onError(error -> remove(taskId, emitter));
        try {
            if (backlog != null) {
                for (TaskEventResponse event : backlog) {
                    send(emitter, event);
                }
            }
            if (snapshot != null) {
                send(emitter, snapshot);
            }
        } catch (IOException exception) {
            remove(taskId, emitter);
            emitter.completeWithError(exception);
        }
        return emitter;
    }

    public void publish(TaskEventResponse event) {
        List<SseEmitter> listeners = emitters.get(event.taskId());
        if (listeners == null) {
            return;
        }
        listeners.forEach(emitter -> {
            try {
                send(emitter, event);
            } catch (IOException exception) {
                remove(event.taskId(), emitter);
                emitter.completeWithError(exception);
            }
        });
    }

    public int activeEmitterCount() {
        return emitters.values().stream().mapToInt(List::size).sum();
    }

    public Set<String> activeTaskIds() {
        return emitters.keySet();
    }

    private void send(SseEmitter emitter, TaskEventResponse event) throws IOException {
        emitter.send(SseEmitter.event()
                .id(event.eventId() == null ? String.valueOf(System.nanoTime()) : event.eventId().toString())
                .name(event.eventType())
                .data(event));
    }

    private void remove(String taskId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> listeners = emitters.get(taskId);
        if (listeners == null) {
            return;
        }
        listeners.remove(emitter);
        if (listeners.isEmpty()) {
            emitters.remove(taskId);
        }
    }
}
