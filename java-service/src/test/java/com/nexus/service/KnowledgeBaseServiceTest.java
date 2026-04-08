package com.nexus.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nexus.auth.AuthenticatedUser;
import com.nexus.entity.KnowledgeBase;
import com.nexus.entity.KnowledgeDocument;
import com.nexus.entity.KnowledgeDocumentStatus;
import com.nexus.entity.UserRole;
import com.nexus.repository.KnowledgeBaseRepository;
import com.nexus.repository.KnowledgeDocumentRepository;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockMultipartFile;

class KnowledgeBaseServiceTest {

    private static final AuthenticatedUser TEST_USER = new AuthenticatedUser("user-1", "user1", "User One", UserRole.USER);

    @Test
    void shouldQueueUploadedDocumentForAsyncProcessing() {
        KnowledgeBaseRepository knowledgeBaseRepository = mock(KnowledgeBaseRepository.class);
        KnowledgeDocumentRepository knowledgeDocumentRepository = mock(KnowledgeDocumentRepository.class);
        StorageService storageService = mock(StorageService.class);
        DocumentSearchService documentSearchService = mock(DocumentSearchService.class);
        AsyncKnowledgeBaseService asyncKnowledgeBaseService = mock(AsyncKnowledgeBaseService.class);
        when(knowledgeBaseRepository.findById("kb-1")).thenReturn(Optional.of(knowledgeBase()));
        when(knowledgeDocumentRepository.findByKbIdAndFileHash(eq("kb-1"), any())).thenReturn(Optional.empty());
        when(knowledgeDocumentRepository.save(any(KnowledgeDocument.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(storageService.storeDocument(eq("kb-1"), any(), eq("report.pdf"), any())).thenReturn("/tmp/report.pdf");

        KnowledgeBaseService knowledgeBaseService = new KnowledgeBaseService(
                knowledgeBaseRepository,
                knowledgeDocumentRepository,
                storageService,
                documentSearchService,
                provider(asyncKnowledgeBaseService)
        );

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "report.pdf",
                "application/pdf",
                "same-content".getBytes(StandardCharsets.UTF_8)
        );

        var response = knowledgeBaseService.uploadDocument("kb-1", file, TEST_USER);

        assertThat(response.duplicate()).isFalse();
        assertThat(response.status()).isEqualTo("UPLOADED");
        assertThat(response.message()).contains("后台开始解析与索引");
        verify(knowledgeDocumentRepository).save(any(KnowledgeDocument.class));
        verify(asyncKnowledgeBaseService).processDocument(response.docId());
    }

    @Test
    void shouldReturnExistingDocumentWhenFileHashAlreadyExists() {
        KnowledgeBaseRepository knowledgeBaseRepository = mock(KnowledgeBaseRepository.class);
        KnowledgeDocumentRepository knowledgeDocumentRepository = mock(KnowledgeDocumentRepository.class);
        StorageService storageService = mock(StorageService.class);
        DocumentSearchService documentSearchService = mock(DocumentSearchService.class);
        AsyncKnowledgeBaseService asyncKnowledgeBaseService = mock(AsyncKnowledgeBaseService.class);
        KnowledgeDocument existingDocument = new KnowledgeDocument();
        existingDocument.setId("doc-existing");
        existingDocument.setChunkCount(9);
        existingDocument.setStatus(KnowledgeDocumentStatus.READY);
        existingDocument.setIndexVersion(3L);
        when(knowledgeBaseRepository.findById("kb-1")).thenReturn(Optional.of(knowledgeBase()));
        when(knowledgeDocumentRepository.findByKbIdAndFileHash(eq("kb-1"), any())).thenReturn(Optional.of(existingDocument));

        KnowledgeBaseService knowledgeBaseService = new KnowledgeBaseService(
                knowledgeBaseRepository,
                knowledgeDocumentRepository,
                storageService,
                documentSearchService,
                provider(asyncKnowledgeBaseService)
        );

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "duplicate.pdf",
                "application/pdf",
                "same-content".getBytes(StandardCharsets.UTF_8)
        );

        var response = knowledgeBaseService.uploadDocument("kb-1", file, TEST_USER);

        assertThat(response.docId()).isEqualTo("doc-existing");
        assertThat(response.status()).isEqualTo("READY");
        assertThat(response.chunksCount()).isEqualTo(9);
        assertThat(response.duplicate()).isTrue();
        verify(storageService, never()).storeDocument(any(), any(), any(), any());
        verify(asyncKnowledgeBaseService, never()).processDocument(any());
    }

    private KnowledgeBase knowledgeBase() {
        KnowledgeBase knowledgeBase = new KnowledgeBase();
        knowledgeBase.setId("kb-1");
        knowledgeBase.setUserId(TEST_USER.userId());
        knowledgeBase.setName("KB");
        return knowledgeBase;
    }

    private ObjectProvider<AsyncKnowledgeBaseService> provider(AsyncKnowledgeBaseService service) {
        return new ObjectProvider<>() {
            @Override
            public AsyncKnowledgeBaseService getObject(Object... args) {
                return service;
            }

            @Override
            public AsyncKnowledgeBaseService getObject() {
                return service;
            }

            @Override
            public AsyncKnowledgeBaseService getIfAvailable() {
                return service;
            }

            @Override
            public AsyncKnowledgeBaseService getIfUnique() {
                return service;
            }

            @Override
            public java.util.stream.Stream<AsyncKnowledgeBaseService> stream() {
                return java.util.stream.Stream.of(service);
            }

            @Override
            public java.util.stream.Stream<AsyncKnowledgeBaseService> orderedStream() {
                return stream();
            }
        };
    }
}
