package com.nexus.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nexus.auth.AuthenticatedUser;
import com.nexus.entity.KnowledgeBase;
import com.nexus.entity.ResearchTask;
import com.nexus.entity.ResearchTaskStatus;
import com.nexus.entity.TaskEventType;
import com.nexus.entity.UserRole;
import com.nexus.repository.KnowledgeBaseRepository;
import com.nexus.repository.ResearchTaskRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class ResearchTaskServiceTest {

    private static final AuthenticatedUser TEST_USER = new AuthenticatedUser("user-1", "user1", "User One", UserRole.USER);

    @Test
    void shouldCreatePendingTaskAndDispatchAsyncExecution() {
        ResearchTaskRepository researchTaskRepository = mock(ResearchTaskRepository.class);
        KnowledgeBaseRepository knowledgeBaseRepository = mock(KnowledgeBaseRepository.class);
        TaskEventService taskEventService = mock(TaskEventService.class);
        AsyncResearchService asyncResearchService = mock(AsyncResearchService.class);
        when(researchTaskRepository.save(any(ResearchTask.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(taskEventService.record(any(), eq(TaskEventType.PROGRESS), any(), any())).thenReturn(null);
        when(knowledgeBaseRepository.findById("kb-1")).thenReturn(Optional.of(knowledgeBase()));

        ResearchTaskService service = new ResearchTaskService(
                researchTaskRepository,
                knowledgeBaseRepository,
                taskEventService,
                provider(asyncResearchService)
        );

        ResearchTask task = service.createTask("AI market research", "kb-1", TEST_USER);

        assertThat(task.getId()).isNotBlank();
        assertThat(task.getStatus()).isEqualTo(ResearchTaskStatus.PENDING);
        assertThat(task.getKbId()).isEqualTo("kb-1");
        assertThat(task.getUserId()).isEqualTo(TEST_USER.userId());
        verify(researchTaskRepository).save(task);
        verify(asyncResearchService).executeResearch(task.getId());
    }

    @Test
    void shouldRetryFailedTaskAndDispatchAsyncExecution() {
        ResearchTaskRepository researchTaskRepository = mock(ResearchTaskRepository.class);
        KnowledgeBaseRepository knowledgeBaseRepository = mock(KnowledgeBaseRepository.class);
        TaskEventService taskEventService = mock(TaskEventService.class);
        AsyncResearchService asyncResearchService = mock(AsyncResearchService.class);
        ResearchTask existing = new ResearchTask();
        existing.setId("task-1");
        existing.setTopic("AI in healthcare");
        existing.setUserId(TEST_USER.userId());
        existing.setStatus(ResearchTaskStatus.FAILED);
        existing.setRetryCount(1);
        when(researchTaskRepository.findById("task-1")).thenReturn(Optional.of(existing));
        when(researchTaskRepository.save(any(ResearchTask.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(taskEventService.record(any(), eq(TaskEventType.PROGRESS), any(), any())).thenReturn(null);

        ResearchTaskService service = new ResearchTaskService(
                researchTaskRepository,
                knowledgeBaseRepository,
                taskEventService,
                provider(asyncResearchService)
        );

        ResearchTask task = service.retryTask("task-1", TEST_USER);

        assertThat(task.getStatus()).isEqualTo(ResearchTaskStatus.RETRYING);
        assertThat(task.getRetryCount()).isEqualTo(2);
        assertThat(task.getTraceId()).isNotBlank();
        verify(asyncResearchService).executeResearch("task-1");
    }

    private KnowledgeBase knowledgeBase() {
        KnowledgeBase knowledgeBase = new KnowledgeBase();
        knowledgeBase.setId("kb-1");
        knowledgeBase.setUserId(TEST_USER.userId());
        return knowledgeBase;
    }

    private ObjectProvider<AsyncResearchService> provider(AsyncResearchService service) {
        return new ObjectProvider<>() {
            @Override
            public AsyncResearchService getObject(Object... args) {
                return service;
            }

            @Override
            public AsyncResearchService getObject() {
                return service;
            }

            @Override
            public AsyncResearchService getIfAvailable() {
                return service;
            }

            @Override
            public AsyncResearchService getIfUnique() {
                return service;
            }

            @Override
            public java.util.stream.Stream<AsyncResearchService> stream() {
                return java.util.stream.Stream.of(service);
            }

            @Override
            public java.util.stream.Stream<AsyncResearchService> orderedStream() {
                return stream();
            }
        };
    }
}
