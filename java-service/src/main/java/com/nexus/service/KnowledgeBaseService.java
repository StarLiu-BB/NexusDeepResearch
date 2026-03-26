package com.nexus.service;

import com.nexus.dto.CreateKnowledgeBaseRequest;
import com.nexus.dto.CreateKnowledgeBaseResponse;
import com.nexus.dto.IngestResult;
import com.nexus.dto.UploadDocumentResponse;
import com.nexus.entity.KnowledgeBase;
import com.nexus.entity.KnowledgeDocument;
import com.nexus.entity.KnowledgeDocumentStatus;
import com.nexus.repository.KnowledgeBaseRepository;
import com.nexus.repository.KnowledgeDocumentRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class KnowledgeBaseService {

    private final KnowledgeBaseRepository knowledgeBaseRepository;
    private final KnowledgeDocumentRepository knowledgeDocumentRepository;
    private final DocumentSearchService documentSearchService;

    public KnowledgeBaseService(
            KnowledgeBaseRepository knowledgeBaseRepository,
            KnowledgeDocumentRepository knowledgeDocumentRepository,
            DocumentSearchService documentSearchService
    ) {
        this.knowledgeBaseRepository = knowledgeBaseRepository;
        this.knowledgeDocumentRepository = knowledgeDocumentRepository;
        this.documentSearchService = documentSearchService;
    }

    @Transactional
    public CreateKnowledgeBaseResponse createKnowledgeBase(CreateKnowledgeBaseRequest request) {
        String normalizedName = normalize(request.name());
        KnowledgeBase knowledgeBase = new KnowledgeBase();
        knowledgeBase.setId(UUID.randomUUID().toString());
        knowledgeBase.setUserId(normalize(request.userId()));
        knowledgeBase.setName(normalizedName == null ? "Untitled Knowledge Base" : normalizedName);
        knowledgeBase.setCreatedAt(LocalDateTime.now());
        knowledgeBaseRepository.save(knowledgeBase);

        return new CreateKnowledgeBaseResponse(knowledgeBase.getId());
    }

    @Transactional
    public UploadDocumentResponse uploadDocument(String kbId, MultipartFile file) {
        if (!knowledgeBaseRepository.existsById(kbId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Knowledge base not found");
        }

        String fileHash = calculateMd5(file);
        Optional<KnowledgeDocument> existingDocument = knowledgeDocumentRepository.findByFileHash(fileHash);
        if (existingDocument.isPresent()) {
            KnowledgeDocument document = existingDocument.get();
            return new UploadDocumentResponse(
                    document.getId(),
                    document.getStatus().name(),
                    document.getChunkCount() == null ? 0 : document.getChunkCount(),
                    true
            );
        }

        IngestResult ingestResult = documentSearchService.ingestDocument(file, kbId);
        KnowledgeDocument document = new KnowledgeDocument();
        document.setId(UUID.randomUUID().toString());
        document.setKbId(kbId);
        document.setFilename(file.getOriginalFilename());
        document.setFileHash(fileHash);
        document.setChunkCount(ingestResult.chunksCount());
        document.setStatus(resolveStatus(ingestResult.status()));
        document.setCreatedAt(LocalDateTime.now());
        knowledgeDocumentRepository.save(document);

        return new UploadDocumentResponse(
                document.getId(),
                document.getStatus().name(),
                document.getChunkCount() == null ? 0 : document.getChunkCount(),
                false
        );
    }

    private String calculateMd5(MultipartFile file) {
        try {
            return DigestUtils.md5DigestAsHex(file.getBytes());
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to calculate file MD5", exception);
        }
    }

    private KnowledgeDocumentStatus resolveStatus(String status) {
        if ("success".equalsIgnoreCase(status)) {
            return KnowledgeDocumentStatus.READY;
        }
        return KnowledgeDocumentStatus.FAILED;
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }
}
