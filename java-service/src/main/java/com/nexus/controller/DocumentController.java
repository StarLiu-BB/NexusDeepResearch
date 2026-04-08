package com.nexus.controller;

import com.nexus.auth.CurrentUserService;
import com.nexus.dto.CreateKnowledgeBaseRequest;
import com.nexus.dto.CreateKnowledgeBaseResponse;
import com.nexus.dto.KnowledgeBaseResponse;
import com.nexus.dto.KnowledgeDocumentResponse;
import com.nexus.dto.UploadDocumentResponse;
import com.nexus.service.KnowledgeBaseService;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class DocumentController {

    private final KnowledgeBaseService knowledgeBaseService;
    private final CurrentUserService currentUserService;

    public DocumentController(KnowledgeBaseService knowledgeBaseService, CurrentUserService currentUserService) {
        this.knowledgeBaseService = knowledgeBaseService;
        this.currentUserService = currentUserService;
    }

    @PostMapping("/knowledge-bases")
    public CreateKnowledgeBaseResponse createKnowledgeBase(@RequestBody CreateKnowledgeBaseRequest request) {
        return knowledgeBaseService.createKnowledgeBase(request, currentUserService.requireUser());
    }

    @GetMapping("/knowledge-bases")
    public List<KnowledgeBaseResponse> listKnowledgeBases() {
        return knowledgeBaseService.listKnowledgeBases(currentUserService.requireUser());
    }

    @PostMapping(value = "/knowledge-bases/{kbId}/docs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UploadDocumentResponse uploadDocument(@PathVariable String kbId, @RequestParam("file") MultipartFile file) {
        return knowledgeBaseService.uploadDocument(kbId, file, currentUserService.requireUser());
    }

    @GetMapping("/knowledge-bases/{kbId}/docs")
    public List<KnowledgeDocumentResponse> listDocuments(@PathVariable String kbId) {
        return knowledgeBaseService.listDocuments(kbId, currentUserService.requireUser());
    }

    @PostMapping("/knowledge-bases/{kbId}/docs/{docId}/retry")
    public KnowledgeDocumentResponse retryDocument(@PathVariable String kbId, @PathVariable String docId) {
        return knowledgeBaseService.retryDocument(kbId, docId, currentUserService.requireUser());
    }

    @DeleteMapping("/knowledge-bases/{kbId}/docs/{docId}")
    public Map<String, String> deleteDocument(@PathVariable String kbId, @PathVariable String docId) {
        knowledgeBaseService.deleteDocument(kbId, docId, currentUserService.requireUser());
        return Map.of("status", "success");
    }

    @PostMapping("/knowledge-bases/{kbId}/rebuild")
    public Map<String, Object> rebuildKnowledgeBase(@PathVariable String kbId) {
        int requeued = knowledgeBaseService.rebuildKnowledgeBase(kbId, currentUserService.requireUser());
        return Map.of("status", "success", "requeued", requeued);
    }
}
