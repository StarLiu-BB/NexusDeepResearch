package com.nexus.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.nexus.agent.OrchestratorAgent;
import com.nexus.entity.ResearchTask;
import com.nexus.entity.ResearchTaskStatus;
import com.nexus.repository.KnowledgeBaseRepository;
import com.nexus.repository.ResearchTaskRepository;
import java.lang.reflect.Proxy;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

class ResearchTaskServiceTest {

    @Test
    void shouldCreatePendingTaskAndDispatchAsyncExecution() {
        Map<String, ResearchTask> store = new LinkedHashMap<>();
        AtomicReference<String> dispatchedTaskId = new AtomicReference<>();
        ResearchTaskService[] holder = new ResearchTaskService[1];

        ResearchTaskService service = new ResearchTaskService(
                researchTaskRepository(store),
                knowledgeBaseRepository(true),
                (sessionId, topic, kbId) -> "unused",
                new SseEmitterService(),
                objectProvider(() -> holder[0])
        ) {
            @Override
            public void executeResearch(String taskId) {
                dispatchedTaskId.set(taskId);
            }
        };
        holder[0] = service;

        ResearchTask task = service.createTask("AI market research", "kb-1", "user-1");

        assertThat(task.getId()).isNotBlank();
        assertThat(task.getStatus()).isEqualTo(ResearchTaskStatus.PENDING);
        assertThat(task.getKbId()).isEqualTo("kb-1");
        assertThat(task.getUserId()).isEqualTo("user-1");
        assertThat(store).containsKey(task.getId());
        assertThat(dispatchedTaskId.get()).isEqualTo(task.getId());
    }

    @Test
    void shouldExecuteResearchAndPersistMarkdownReport() {
        Map<String, ResearchTask> store = new LinkedHashMap<>();
        ResearchTask task = new ResearchTask();
        task.setId("task-1");
        task.setTopic("AI in healthcare");
        task.setStatus(ResearchTaskStatus.PENDING);
        task.setCreatedAt(LocalDateTime.now());
        task.setUpdatedAt(LocalDateTime.now());
        store.put(task.getId(), task);

        AtomicBoolean completed = new AtomicBoolean(false);
        ResearchTaskService service = new ResearchTaskService(
                researchTaskRepository(store),
                knowledgeBaseRepository(true),
                (sessionId, topic, kbId) -> """
                        ## 执行摘要
                        测试报告
                        """,
                new SseEmitterService() {
                    @Override
                    public void completeEmitter(String taskId) {
                        completed.set(true);
                    }
                },
                objectProvider(() -> null)
        );

        service.executeResearch("task-1");

        ResearchTask updatedTask = store.get("task-1");
        assertThat(updatedTask.getStatus()).isEqualTo(ResearchTaskStatus.COMPLETED);
        assertThat(updatedTask.getReport()).contains("## 执行摘要");
        assertThat(completed.get()).isTrue();
    }

    private ResearchTaskRepository researchTaskRepository(Map<String, ResearchTask> store) {
        return (ResearchTaskRepository) Proxy.newProxyInstance(
                ResearchTaskRepository.class.getClassLoader(),
                new Class<?>[]{ResearchTaskRepository.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "save" -> {
                        ResearchTask task = (ResearchTask) args[0];
                        store.put(task.getId(), task);
                        yield task;
                    }
                    case "findById" -> Optional.ofNullable(store.get(args[0]));
                    case "findAll" -> {
                        if (args.length == 1 && args[0] instanceof Pageable) {
                            yield new PageImpl<>(store.values().stream().toList(), (Pageable) args[0], store.size());
                        }
                        yield store.values().stream().toList();
                    }
                    case "count" -> (long) store.size();
                    case "existsById" -> store.containsKey(args[0]);
                    case "toString" -> "ResearchTaskRepositoryStub";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException("Unsupported method: " + method.getName());
                }
        );
    }

    private KnowledgeBaseRepository knowledgeBaseRepository(boolean exists) {
        return (KnowledgeBaseRepository) Proxy.newProxyInstance(
                KnowledgeBaseRepository.class.getClassLoader(),
                new Class<?>[]{KnowledgeBaseRepository.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "existsById" -> exists;
                    case "toString" -> "KnowledgeBaseRepositoryStub";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException("Unsupported method: " + method.getName());
                }
        );
    }

    private ObjectProvider<ResearchTaskService> objectProvider(java.util.function.Supplier<ResearchTaskService> supplier) {
        return new ObjectProvider<>() {
            @Override
            public ResearchTaskService getObject(Object... args) {
                return supplier.get();
            }

            @Override
            public ResearchTaskService getIfAvailable() {
                return supplier.get();
            }

            @Override
            public ResearchTaskService getIfUnique() {
                return supplier.get();
            }

            @Override
            public ResearchTaskService getObject() {
                return supplier.get();
            }

            @Override
            public Stream<ResearchTaskService> stream() {
                ResearchTaskService service = supplier.get();
                return service == null ? Stream.empty() : Stream.of(service);
            }

            @Override
            public Stream<ResearchTaskService> orderedStream() {
                return stream();
            }
        };
    }
}
