package com.nexus.service;

import com.nexus.dto.ReportCitationResponse;
import com.nexus.entity.ReportCitation;
import com.nexus.entity.ResearchReport;
import com.nexus.entity.ResearchTask;
import com.nexus.repository.ReportCitationRepository;
import com.nexus.repository.ResearchReportRepository;
import com.nexus.service.internal.EvidenceItem;
import com.nexus.service.internal.WorkflowResult;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class ResearchReportService {

    private final ResearchReportRepository researchReportRepository;
    private final ReportCitationRepository reportCitationRepository;

    public ResearchReportService(
            ResearchReportRepository researchReportRepository,
            ReportCitationRepository reportCitationRepository
    ) {
        this.researchReportRepository = researchReportRepository;
        this.reportCitationRepository = reportCitationRepository;
    }

    @Transactional
    public ResearchReport saveReport(ResearchTask task, WorkflowResult result) {
        ResearchReport existing = task.getReportId() == null ? null : researchReportRepository.findById(task.getReportId()).orElse(null);
        if (existing != null) {
            reportCitationRepository.deleteByReportId(existing.getId());
        }
        ResearchReport report = existing == null ? new ResearchReport() : existing;
        report.setId(existing == null ? UUID.randomUUID().toString() : existing.getId());
        report.setTaskId(task.getId());
        report.setTitle(result.title());
        report.setSummary(result.summary());
        report.setMarkdown(result.markdown());
        report.setConfidenceNote(result.confidenceNote());
        report.setCreatedAt(existing == null ? LocalDateTime.now() : existing.getCreatedAt());
        researchReportRepository.save(report);
        persistCitations(report.getId(), task.getId(), result.evidenceItems());
        return report;
    }

    public List<ReportCitationResponse> listCitations(String taskId) {
        return reportCitationRepository.findByTaskIdOrderByCreatedAtAsc(taskId).stream()
                .map(citation -> new ReportCitationResponse(
                        citation.getId(),
                        citation.getSectionName(),
                        citation.getClaimText(),
                        citation.getSourceType(),
                        citation.getSourceTitle(),
                        citation.getFileName(),
                        citation.getPageNumber(),
                        citation.getSourceUrl(),
                        citation.getSnippet(),
                        citation.getConfidence()
                ))
                .toList();
    }

    public ExportedReport export(String reportId, String format) {
        ResearchReport report = researchReportRepository.findById(reportId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found"));
        if ("pdf".equalsIgnoreCase(format)) {
            return new ExportedReport(toPdf(report), "application/pdf", sanitizeFileName(report.getTitle()) + ".pdf");
        }
        return new ExportedReport(report.getMarkdown().getBytes(StandardCharsets.UTF_8), "text/markdown; charset=UTF-8", sanitizeFileName(report.getTitle()) + ".md");
    }

    private void persistCitations(String reportId, String taskId, List<EvidenceItem> evidenceItems) {
        if (evidenceItems == null) {
            return;
        }
        for (EvidenceItem evidence : evidenceItems) {
            ReportCitation citation = new ReportCitation();
            citation.setId(UUID.randomUUID().toString());
            citation.setReportId(reportId);
            citation.setTaskId(taskId);
            citation.setSectionName("主要发现");
            citation.setClaimText(evidence.claimText());
            citation.setSourceType(evidence.sourceType());
            citation.setSourceTitle(evidence.sourceTitle());
            citation.setFileName(evidence.fileName());
            citation.setPageNumber(evidence.pageNumber());
            citation.setSourceUrl(evidence.sourceUrl());
            citation.setSnippet(evidence.snippet());
            citation.setConfidence(evidence.confidence());
            citation.setCreatedAt(LocalDateTime.now());
            reportCitationRepository.save(citation);
        }
    }

    private byte[] toPdf(ResearchReport report) {
        String text = (report.getTitle() == null ? "Research Report" : report.getTitle()) + "\n\n" + (report.getMarkdown() == null ? "" : report.getMarkdown());
        String escaped = escapePdfText(text);
        byte[] contentStream = ("BT\n/F1 12 Tf\n50 780 Td\n14 TL\n(" + escaped.replace("\n", ") Tj\nT* (" ) + ") Tj\nET").getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeAscii(out, "%PDF-1.4\n");
        int obj1 = out.size();
        writeAscii(out, "1 0 obj<< /Type /Catalog /Pages 2 0 R >>endobj\n");
        int obj2 = out.size();
        writeAscii(out, "2 0 obj<< /Type /Pages /Kids [3 0 R] /Count 1 >>endobj\n");
        int obj3 = out.size();
        writeAscii(out, "3 0 obj<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>endobj\n");
        int obj4 = out.size();
        writeAscii(out, "4 0 obj<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>endobj\n");
        int obj5 = out.size();
        writeAscii(out, "5 0 obj<< /Length " + contentStream.length + " >>stream\n");
        out.writeBytes(contentStream);
        writeAscii(out, "\nendstream\nendobj\n");
        int xref = out.size();
        writeAscii(out, "xref\n0 6\n0000000000 65535 f \n");
        writeAscii(out, String.format("%010d 00000 n \n", obj1));
        writeAscii(out, String.format("%010d 00000 n \n", obj2));
        writeAscii(out, String.format("%010d 00000 n \n", obj3));
        writeAscii(out, String.format("%010d 00000 n \n", obj4));
        writeAscii(out, String.format("%010d 00000 n \n", obj5));
        writeAscii(out, "trailer<< /Size 6 /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF");
        return out.toByteArray();
    }

    private void writeAscii(ByteArrayOutputStream out, String value) {
        out.writeBytes(value.getBytes(StandardCharsets.US_ASCII));
    }

    private String escapePdfText(String value) {
        return value.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)").replace("\r", "");
    }

    private String sanitizeFileName(String value) {
        String base = value == null || value.isBlank() ? "research-report" : value;
        return base.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    public record ExportedReport(byte[] content, String contentType, String fileName) {
    }
}
