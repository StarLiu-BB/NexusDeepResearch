package com.nexus.service;

import com.nexus.dto.IngestResult;
import com.nexus.entity.KnowledgeDocument;
import com.nexus.entity.KnowledgeDocumentStatus;
import com.nexus.repository.KnowledgeDocumentRepository;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AsyncKnowledgeBaseService {

    private static final Logger log = LoggerFactory.getLogger(AsyncKnowledgeBaseService.class);

    private final KnowledgeDocumentRepository knowledgeDocumentRepository;
    private final StorageService storageService;
    private final DocumentSearchService documentSearchService;

    public AsyncKnowledgeBaseService(
            KnowledgeDocumentRepository knowledgeDocumentRepository,
            StorageService storageService,
            DocumentSearchService documentSearchService
    ) {
        this.knowledgeDocumentRepository = knowledgeDocumentRepository;
        this.storageService = storageService;
        this.documentSearchService = documentSearchService;
    }

    @Async("agentExecutor")
    @Transactional
    public void processDocument(String docId) {
        KnowledgeDocument document = knowledgeDocumentRepository.findById(docId).orElse(null);
        if (document == null || document.getStatus() == KnowledgeDocumentStatus.DELETED) {
            return;
        }
        try {
            document.setStatus(KnowledgeDocumentStatus.PROCESSING);
            document.setUpdatedAt(LocalDateTime.now());
            knowledgeDocumentRepository.save(document);

            byte[] bytes = storageService.readBytes(document.getStoragePath());
            IngestResult result = documentSearchService.ingestDocument(
                    document.getKbId(),
                    document.getId(),
                    document.getFileHash(),
                    document.getFilename(),
                    "application/octet-stream",
                    bytes
            );
            if (!"success".equalsIgnoreCase(result.status())) {
                throw new IllegalStateException(result.message() == null ? "Python ingest failed" : result.message());
            }
            document.setStatus(KnowledgeDocumentStatus.READY);
            document.setChunkCount(result.chunksCount());
            document.setPageCount(result.pageCount());
            document.setIndexVersion(result.indexVersion());
            document.setErrorMessage(null);
            document.setLastIndexedAt(LocalDateTime.now());
            document.setUpdatedAt(LocalDateTime.now());
            knowledgeDocumentRepository.save(document);
        } catch (Exception exception) {
            document.setStatus(KnowledgeDocumentStatus.FAILED);
            document.setErrorMessage(exception.getMessage());
            document.setUpdatedAt(LocalDateTime.now());
            knowledgeDocumentRepository.save(document);
            log.error("Document {} processing failed", docId, exception);
        }
    }
}
