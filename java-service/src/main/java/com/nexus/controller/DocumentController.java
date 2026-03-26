package com.nexus.controller;

import com.nexus.dto.CreateKnowledgeBaseRequest;
import com.nexus.dto.CreateKnowledgeBaseResponse;
import com.nexus.dto.UploadDocumentResponse;
import com.nexus.service.KnowledgeBaseService;
import org.springframework.http.MediaType;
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

    public DocumentController(KnowledgeBaseService knowledgeBaseService) {
        this.knowledgeBaseService = knowledgeBaseService;
    }

    @PostMapping("/knowledge-bases")
    public CreateKnowledgeBaseResponse createKnowledgeBase(@RequestBody CreateKnowledgeBaseRequest request) {
        return knowledgeBaseService.createKnowledgeBase(request);
    }

    @PostMapping(value = "/knowledge-bases/{kbId}/docs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UploadDocumentResponse uploadDocument(
            @PathVariable String kbId,
            @RequestParam("file") MultipartFile file
    ) {
        return knowledgeBaseService.uploadDocument(kbId, file);
    }
}
