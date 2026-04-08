package com.nexus.controller;

import com.nexus.auth.CurrentUserService;
import com.nexus.entity.ResearchTask;
import com.nexus.service.ResearchReportService;
import com.nexus.service.ResearchTaskService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final ResearchReportService researchReportService;
    private final ResearchTaskService researchTaskService;
    private final CurrentUserService currentUserService;

    public ReportController(
            ResearchReportService researchReportService,
            ResearchTaskService researchTaskService,
            CurrentUserService currentUserService
    ) {
        this.researchReportService = researchReportService;
        this.researchTaskService = researchTaskService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/{reportId}/export")
    public ResponseEntity<byte[]> exportReport(
            @PathVariable String reportId,
            @RequestParam(defaultValue = "markdown") String format
    ) {
        ResearchTask task = researchTaskService.listTasks(currentUserService.requireUser(), org.springframework.data.domain.PageRequest.of(0, 200), null, null)
                .stream()
                .filter(item -> reportId.equals(item.getReportId()))
                .findFirst()
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Report not found"));
        researchTaskService.getTaskOrThrow(task.getId(), currentUserService.requireUser());
        ResearchReportService.ExportedReport exportedReport = researchReportService.export(reportId, format);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(exportedReport.fileName()).build().toString())
                .contentType(MediaType.parseMediaType(exportedReport.contentType()))
                .body(exportedReport.content());
    }
}
