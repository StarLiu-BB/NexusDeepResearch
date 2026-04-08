package com.nexus.service;

import com.nexus.auth.AuthenticatedUser;
import com.nexus.dto.CreateKnowledgeBaseRequest;
import com.nexus.dto.CreateKnowledgeBaseResponse;
import com.nexus.dto.KnowledgeBaseResponse;
import com.nexus.dto.KnowledgeDocumentResponse;
import com.nexus.dto.UploadDocumentResponse;
import com.nexus.entity.KnowledgeBase;
import com.nexus.entity.KnowledgeDocument;
import com.nexus.entity.KnowledgeDocumentStatus;
import com.nexus.repository.KnowledgeBaseRepository;
import com.nexus.repository.KnowledgeDocumentRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class KnowledgeBaseService {

    private final KnowledgeBaseRepository knowledgeBaseRepository;
    private final KnowledgeDocumentRepository knowledgeDocumentRepository;
    private final StorageService storageService;
    private final DocumentSearchService documentSearchService;
    private final ObjectProvider<AsyncKnowledgeBaseService> asyncKnowledgeBaseServiceProvider;

    public KnowledgeBaseService(
            KnowledgeBaseRepository knowledgeBaseRepository,
            KnowledgeDocumentRepository knowledgeDocumentRepository,
            StorageService storageService,
            DocumentSearchService documentSearchService,
            ObjectProvider<AsyncKnowledgeBaseService> asyncKnowledgeBaseServiceProvider
    ) {
        this.knowledgeBaseRepository = knowledgeBaseRepository;
        this.knowledgeDocumentRepository = knowledgeDocumentRepository;
        this.storageService = storageService;
        this.documentSearchService = documentSearchService;
        this.asyncKnowledgeBaseServiceProvider = asyncKnowledgeBaseServiceProvider;
    }

    @Transactional
    public CreateKnowledgeBaseResponse createKnowledgeBase(CreateKnowledgeBaseRequest request, AuthenticatedUser user) {
        KnowledgeBase knowledgeBase = new KnowledgeBase();
        knowledgeBase.setId(UUID.randomUUID().toString());
        knowledgeBase.setUserId(user.userId());
        knowledgeBase.setName(StringUtils.hasText(request.name()) ? request.name().trim() : "Untitled Knowledge Base");
        knowledgeBase.setCreatedAt(LocalDateTime.now());
        knowledgeBaseRepository.save(knowledgeBase);
        return new CreateKnowledgeBaseResponse(knowledgeBase.getId(), knowledgeBase.getName(), knowledgeBase.getCreatedAt());
    }

    public List<KnowledgeBaseResponse> listKnowledgeBases(AuthenticatedUser user) {
        return knowledgeBaseRepository.findByUserIdOrderByCreatedAtDesc(user.userId()).stream()
                .map(base -> new KnowledgeBaseResponse(base.getId(), base.getName(), base.getCreatedAt()))
                .toList();
    }

    @Transactional
    public UploadDocumentResponse uploadDocument(String kbId, MultipartFile file, AuthenticatedUser user) {
        KnowledgeBase knowledgeBase = getKnowledgeBase(kbId, user);
        String fileHash = calculateMd5(file);
        KnowledgeDocument existing = knowledgeDocumentRepository.findByKbIdAndFileHash(kbId, fileHash).orElse(null);
        if (existing != null && existing.getStatus() != KnowledgeDocumentStatus.DELETED) {
            return new UploadDocumentResponse(
                    existing.getId(),
                    existing.getStatus().name(),
                    existing.getChunkCount() == null ? 0 : existing.getChunkCount(),
                    true,
                    "检测到重复文档，复用现有记录。",
                    existing.getIndexVersion()
            );
        }
        try {
            byte[] bytes = file.getBytes();
            KnowledgeDocument document = existing == null ? new KnowledgeDocument() : existing;
            document.setId(existing == null ? UUID.randomUUID().toString() : existing.getId());
            document.setKbId(knowledgeBase.getId());
            document.setFilename(file.getOriginalFilename());
            document.setFileHash(fileHash);
            document.setFileSize((long) bytes.length);
            document.setSourceType("upload");
            document.setSourceUrl(null);
            document.setStatus(KnowledgeDocumentStatus.UPLOADED);
            document.setErrorMessage(null);
            document.setCreatedAt(existing == null ? LocalDateTime.now() : existing.getCreatedAt());
            document.setUpdatedAt(LocalDateTime.now());
            document.setStoragePath(storageService.storeDocument(knowledgeBase.getId(), document.getId(), file.getOriginalFilename(), bytes));
            knowledgeDocumentRepository.save(document);
            asyncKnowledgeBaseServiceProvider.getObject().processDocument(document.getId());
            return new UploadDocumentResponse(document.getId(), document.getStatus().name(), 0, false, "文档已接收，后台开始解析与索引。", null);
        } catch (Exception exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to store upload", exception);
        }
    }

    public List<KnowledgeDocumentResponse> listDocuments(String kbId, AuthenticatedUser user) {
        getKnowledgeBase(kbId, user);
        return knowledgeDocumentRepository.findByKbIdOrderByCreatedAtDesc(kbId).stream()
                .map(this::toDocumentResponse)
                .toList();
    }

    @Transactional
    public KnowledgeDocumentResponse retryDocument(String kbId, String docId, AuthenticatedUser user) {
        getKnowledgeBase(kbId, user);
        KnowledgeDocument document = getDocument(kbId, docId);
        if (document.getStatus() != KnowledgeDocumentStatus.FAILED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only failed documents can be retried");
        }
        document.setStatus(KnowledgeDocumentStatus.UPLOADED);
        document.setErrorMessage(null);
        document.setUpdatedAt(LocalDateTime.now());
        knowledgeDocumentRepository.save(document);
        asyncKnowledgeBaseServiceProvider.getObject().processDocument(document.getId());
        return toDocumentResponse(document);
    }

    @Transactional
    public void deleteDocument(String kbId, String docId, AuthenticatedUser user) {
        getKnowledgeBase(kbId, user);
        KnowledgeDocument document = getDocument(kbId, docId);
        if (document.getStatus() != KnowledgeDocumentStatus.DELETED) {
            documentSearchService.deleteDocument(kbId, docId);
        }
        document.setStatus(KnowledgeDocumentStatus.DELETED);
        document.setUpdatedAt(LocalDateTime.now());
        knowledgeDocumentRepository.save(document);
        storageService.delete(document.getStoragePath());
    }

    @Transactional
    public int rebuildKnowledgeBase(String kbId, AuthenticatedUser user) {
        getKnowledgeBase(kbId, user);
        documentSearchService.rebuildKnowledgeBase(kbId);
        List<KnowledgeDocument> documents = knowledgeDocumentRepository.findByKbIdAndStatusNotOrderByCreatedAtAsc(kbId, KnowledgeDocumentStatus.DELETED);
        for (KnowledgeDocument document : documents) {
            document.setStatus(KnowledgeDocumentStatus.UPLOADED);
            document.setErrorMessage(null);
            document.setUpdatedAt(LocalDateTime.now());
            knowledgeDocumentRepository.save(document);
            asyncKnowledgeBaseServiceProvider.getObject().processDocument(document.getId());
        }
        return documents.size();
    }

    private KnowledgeBase getKnowledgeBase(String kbId, AuthenticatedUser user) {
        KnowledgeBase knowledgeBase = knowledgeBaseRepository.findById(kbId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Knowledge base not found"));
        if (!user.isAdmin() && !knowledgeBase.getUserId().equals(user.userId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Knowledge base access denied");
        }
        return knowledgeBase;
    }

    private KnowledgeDocument getDocument(String kbId, String docId) {
        KnowledgeDocument document = knowledgeDocumentRepository.findById(docId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
        if (!kbId.equals(document.getKbId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found in knowledge base");
        }
        return document;
    }

    private KnowledgeDocumentResponse toDocumentResponse(KnowledgeDocument document) {
        return new KnowledgeDocumentResponse(
                document.getId(),
                document.getKbId(),
                document.getFilename(),
                document.getStatus().name(),
                document.getChunkCount() == null ? 0 : document.getChunkCount(),
                document.getPageCount(),
                document.getFileSize(),
                document.getIndexVersion(),
                document.getSourceType(),
                document.getSourceUrl(),
                document.getErrorMessage(),
                document.getCreatedAt(),
                document.getUpdatedAt(),
                document.getLastIndexedAt()
        );
    }

    private String calculateMd5(MultipartFile file) {
        try {
            return DigestUtils.md5DigestAsHex(file.getBytes());
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to calculate file hash", exception);
        }
    }
}
