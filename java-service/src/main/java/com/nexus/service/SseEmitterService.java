package com.nexus.service;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
@Transactional(readOnly = true)
public class SseEmitterService {

    private static final long TIMEOUT_MILLIS = 5 * 60 * 1000L;

    private final ConcurrentHashMap<String, SseEmitter> emitters = new ConcurrentHashMap<>();

    public SseEmitter createEmitter(String taskId) {
        SseEmitter existingEmitter = emitters.remove(taskId);
        if (existingEmitter != null) {
            try {
                existingEmitter.complete();
            } catch (Exception ignored) {
            }
        }

        SseEmitter emitter = new SseEmitter(TIMEOUT_MILLIS);
        emitter.onCompletion(() -> emitters.remove(taskId));
        emitter.onTimeout(() -> emitters.remove(taskId));
        emitter.onError(error -> emitters.remove(taskId));
        emitters.put(taskId, emitter);
        return emitter;
    }

    public void broadcast(String taskId, String message, int percentage) {
        SseEmitter emitter = emitters.get(taskId);
        if (emitter == null) {
            return;
        }

        Map<String, Object> payload = Map.of(
                "message", message,
                "percentage", percentage,
                "timestamp", OffsetDateTime.now().toString()
        );

        try {
            emitter.send(SseEmitter.event().name("progress").data(payload));
        } catch (Exception exception) {
            emitters.remove(taskId);
            try {
                emitter.completeWithError(exception);
            } catch (Exception ignored) {
            }
        }
    }

    public void completeEmitter(String taskId) {
        SseEmitter emitter = emitters.remove(taskId);
        if (emitter == null) {
            return;
        }

        Map<String, Object> payload = Map.of(
                "message", "Task completed",
                "percentage", 100,
                "timestamp", OffsetDateTime.now().toString()
        );

        try {
            emitter.send(SseEmitter.event().name("complete").data(payload));
        } catch (Exception ignored) {
        } finally {
            try {
                emitter.complete();
            } catch (Exception ignored) {
            }
        }
    }

    public void completeWithError(String taskId, String message) {
        SseEmitter emitter = emitters.remove(taskId);
        if (emitter == null) {
            return;
        }

        Map<String, Object> payload = Map.of(
                "message", message,
                "percentage", 100,
                "timestamp", OffsetDateTime.now().toString()
        );

        try {
            emitter.send(SseEmitter.event().name("error").data(payload));
        } catch (Exception ignored) {
        } finally {
            try {
                emitter.complete();
            } catch (Exception ignored) {
            }
        }
    }
}
