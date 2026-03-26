package com.nexus.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.fail;

import com.nexus.dto.IngestResult;
import com.nexus.dto.UploadDocumentResponse;
import com.nexus.entity.KnowledgeDocument;
import com.nexus.entity.KnowledgeDocumentStatus;
import com.nexus.repository.KnowledgeBaseRepository;
import com.nexus.repository.KnowledgeDocumentRepository;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.DigestUtils;
import org.springframework.web.client.RestTemplate;

class KnowledgeBaseServiceTest {

    @Test
    void shouldPersistUploadedDocumentMetadata() {
        DocumentSearchService documentSearchService = new DocumentSearchService(new RestTemplate()) {
            @Override
            public IngestResult ingestDocument(org.springframework.web.multipart.MultipartFile file, String kbId) {
                return new IngestResult("success", 6);
            }
        };

        List<KnowledgeDocument> savedDocuments = new ArrayList<>();
        KnowledgeBaseService knowledgeBaseService = new KnowledgeBaseService(
                knowledgeBaseRepository(true),
                knowledgeDocumentRepository(Optional.empty(), savedDocuments),
                documentSearchService
        );

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "report.pdf",
                "application/pdf",
                "same-content".getBytes(StandardCharsets.UTF_8)
        );

        UploadDocumentResponse response = knowledgeBaseService.uploadDocument("kb-1", file);

        assertThat(savedDocuments).hasSize(1);
        KnowledgeDocument savedDocument = savedDocuments.get(0);

        assertThat(response.duplicate()).isFalse();
        assertThat(response.status()).isEqualTo("READY");
        assertThat(response.chunksCount()).isEqualTo(6);
        assertThat(savedDocument.getKbId()).isEqualTo("kb-1");
        assertThat(savedDocument.getFilename()).isEqualTo("report.pdf");
        assertThat(savedDocument.getFileHash()).isEqualTo(md5("same-content"));
        assertThat(savedDocument.getStatus()).isEqualTo(KnowledgeDocumentStatus.READY);
        assertThat(savedDocument.getChunkCount()).isEqualTo(6);
    }

    @Test
    void shouldReturnExistingDocumentWhenFileHashAlreadyExists() {
        DocumentSearchService documentSearchService = new DocumentSearchService(new RestTemplate()) {
            @Override
            public IngestResult ingestDocument(org.springframework.web.multipart.MultipartFile file, String kbId) {
                fail("ingestDocument should not be called for duplicate uploads");
                return null;
            }
        };

        KnowledgeDocument existingDocument = new KnowledgeDocument();
        existingDocument.setId("doc-existing");
        existingDocument.setChunkCount(9);
        existingDocument.setStatus(KnowledgeDocumentStatus.READY);

        List<KnowledgeDocument> savedDocuments = new ArrayList<>();
        KnowledgeBaseService knowledgeBaseService = new KnowledgeBaseService(
                knowledgeBaseRepository(true),
                knowledgeDocumentRepository(Optional.of(existingDocument), savedDocuments),
                documentSearchService
        );

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "duplicate.pdf",
                "application/pdf",
                "same-content".getBytes(StandardCharsets.UTF_8)
        );

        UploadDocumentResponse response = knowledgeBaseService.uploadDocument("kb-1", file);

        assertThat(response.docId()).isEqualTo("doc-existing");
        assertThat(response.status()).isEqualTo("READY");
        assertThat(response.chunksCount()).isEqualTo(9);
        assertThat(response.duplicate()).isTrue();
        assertThat(savedDocuments).isEmpty();
    }

    private KnowledgeBaseRepository knowledgeBaseRepository(boolean exists) {
        return (KnowledgeBaseRepository) Proxy.newProxyInstance(
                KnowledgeBaseRepository.class.getClassLoader(),
                new Class<?>[]{KnowledgeBaseRepository.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "existsById" -> exists;
                    case "save" -> args[0];
                    case "toString" -> "KnowledgeBaseRepositoryStub";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException("Unsupported method: " + method.getName());
                }
        );
    }

    private KnowledgeDocumentRepository knowledgeDocumentRepository(
            Optional<KnowledgeDocument> existingDocument,
            List<KnowledgeDocument> savedDocuments
    ) {
        return (KnowledgeDocumentRepository) Proxy.newProxyInstance(
                KnowledgeDocumentRepository.class.getClassLoader(),
                new Class<?>[]{KnowledgeDocumentRepository.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findByFileHash" -> existingDocument;
                    case "save" -> {
                        KnowledgeDocument document = (KnowledgeDocument) args[0];
                        savedDocuments.add(document);
                        yield document;
                    }
                    case "toString" -> "KnowledgeDocumentRepositoryStub";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException("Unsupported method: " + method.getName());
                }
        );
    }

    private String md5(String value) {
        return DigestUtils.md5DigestAsHex(value.getBytes(StandardCharsets.UTF_8));
    }
}
