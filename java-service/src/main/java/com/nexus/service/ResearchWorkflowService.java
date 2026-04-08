package com.nexus.service;

import com.nexus.agent.AnalysisAgent;
import com.nexus.agent.OrchestratorAgent;
import com.nexus.agent.ReportAgent;
import com.nexus.agent.ResearchAgent;
import com.nexus.agent.ReviewerAgent;
import com.nexus.dto.SearchResult;
import com.nexus.service.internal.EvidenceItem;
import com.nexus.service.internal.PreparedResearch;
import com.nexus.service.internal.WebSearchItem;
import com.nexus.service.internal.WorkflowResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional(readOnly = true)
public class ResearchWorkflowService {

    private static final Logger log = LoggerFactory.getLogger(ResearchWorkflowService.class);

    private final OrchestratorAgent orchestratorAgent;
    private final ResearchAgent researchAgent;
    private final AnalysisAgent analysisAgent;
    private final ReportAgent reportAgent;
    private final ReviewerAgent reviewerAgent;
    private final DocumentSearchService documentSearchService;
    private final WebSearchService webSearchService;

    public ResearchWorkflowService(
            OrchestratorAgent orchestratorAgent,
            ResearchAgent researchAgent,
            AnalysisAgent analysisAgent,
            ReportAgent reportAgent,
            ReviewerAgent reviewerAgent,
            DocumentSearchService documentSearchService,
            WebSearchService webSearchService
    ) {
        this.orchestratorAgent = orchestratorAgent;
        this.researchAgent = researchAgent;
        this.analysisAgent = analysisAgent;
        this.reportAgent = reportAgent;
        this.reviewerAgent = reviewerAgent;
        this.documentSearchService = documentSearchService;
        this.webSearchService = webSearchService;
    }

    public PreparedResearch prepareResearch(String topic, String kbId) {
        List<String> subQuestions = resolveSubQuestions(topic, kbId);
        Map<String, EvidenceItem> evidence = new LinkedHashMap<>();
        for (String question : subQuestions) {
            if (StringUtils.hasText(kbId)) {
                for (SearchResult result : documentSearchService.hybridSearch(question, kbId, 3)) {
                    EvidenceItem item = new EvidenceItem(
                            question,
                            result.sourceType() == null ? "knowledge_base" : result.sourceType(),
                            result.fileName() == null ? "Knowledge Base Chunk" : result.fileName(),
                            result.fileName(),
                            result.page(),
                            result.sourceUrl(),
                            result.text(),
                            result.rerankScore() != null ? result.rerankScore() : result.score(),
                            result.chunkId(),
                            result.docId(),
                            question
                    );
                    evidence.putIfAbsent(evidenceKey(item), item);
                }
            }
            for (WebSearchItem result : webSearchService.search(question, 3)) {
                EvidenceItem item = new EvidenceItem(
                        question,
                        "web",
                        result.title(),
                        null,
                        null,
                        result.url(),
                        result.content(),
                        result.confidence(),
                        null,
                        null,
                        question
                );
                evidence.putIfAbsent(evidenceKey(item), item);
            }
        }

        List<EvidenceItem> evidenceItems = new ArrayList<>(evidence.values());
        String evidenceDigest = renderEvidenceDigest(evidenceItems);
        String summary = invokeResearchAgent(topic, evidenceDigest);
        String analysis = invokeAnalysisAgent(topic, summary);
        return new PreparedResearch(subQuestions, evidenceItems, summary, analysis, renderSourcesDigest(evidenceItems));
    }

    public WorkflowResult buildReport(String topic, PreparedResearch preparedResearch) {
        String markdown = invokeReportAgent(topic, preparedResearch.analysis(), preparedResearch.sourcesDigest());
        String confidenceNote = invokeReviewerAgent(topic, markdown, preparedResearch.sourcesDigest());
        String summary = preparedResearch.evidenceSummary();
        if (!StringUtils.hasText(summary)) {
            summary = fallbackSummary(preparedResearch.evidenceItems());
        }
        String titledMarkdown = markdown;
        if (!markdown.startsWith("# ")) {
            titledMarkdown = "# " + topic + "\n\n" + markdown;
        }
        titledMarkdown = titledMarkdown + "\n\n## 置信度说明\n" + confidenceNote;
        return new WorkflowResult(
                topic + " 研究报告",
                summary,
                titledMarkdown,
                confidenceNote,
                preparedResearch.evidenceItems().stream().limit(10).toList()
        );
    }

    private List<String> resolveSubQuestions(String topic, String kbId) {
        List<String> parsed = parseLines(invokeOrchestrator(topic, StringUtils.hasText(kbId) ? "available" : "unavailable"));
        if (!parsed.isEmpty()) {
            return parsed.stream().limit(3).toList();
        }
        return List.of(
                topic + " 的核心背景和定义是什么？",
                topic + " 当前有哪些关键趋势或最新进展？",
                topic + " 相关风险、机会和建议分别是什么？"
        );
    }

    private String invokeOrchestrator(String topic, String kbAvailable) {
        try {
            return orchestratorAgent.createSubQuestions(topic, kbAvailable);
        } catch (Exception exception) {
            log.warn("Orchestrator agent failed, falling back to heuristic questions", exception);
            return "";
        }
    }

    private String invokeResearchAgent(String topic, String evidenceDigest) {
        try {
            String output = researchAgent.summarizeEvidence(topic, evidenceDigest);
            return StringUtils.hasText(output) ? output : fallbackSummary(List.of());
        } catch (Exception exception) {
            log.warn("Research agent failed, using deterministic summary", exception);
            return fallbackSummaryFromDigest(evidenceDigest);
        }
    }

    private String invokeAnalysisAgent(String topic, String summary) {
        try {
            String output = analysisAgent.analyze(topic, summary);
            if (StringUtils.hasText(output)) {
                return output;
            }
        } catch (Exception exception) {
            log.warn("Analysis agent failed, using deterministic analysis", exception);
        }
        return "趋势：材料显示该议题仍在演进。\n风险：部分来源可能存在时效差异，需要持续核验。\n机会：可以结合本地知识库与外部实时来源形成闭环研究。";
    }

    private String invokeReportAgent(String topic, String analysis, String sourcesDigest) {
        try {
            String output = reportAgent.writeReport(topic, analysis, sourcesDigest);
            if (StringUtils.hasText(output)) {
                return output;
            }
        } catch (Exception exception) {
            log.warn("Report agent failed, using deterministic report", exception);
        }
        return fallbackMarkdown(topic, analysis, sourcesDigest);
    }

    private String invokeReviewerAgent(String topic, String report, String citations) {
        try {
            String output = reviewerAgent.review(topic, report, citations);
            if (StringUtils.hasText(output)) {
                return output;
            }
        } catch (Exception exception) {
            log.warn("Reviewer agent failed, using deterministic review note", exception);
        }
        return "已附带知识库与网页来源，仍建议对高风险结论做人工复核。";
    }

    private String renderEvidenceDigest(List<EvidenceItem> evidenceItems) {
        if (evidenceItems.isEmpty()) {
            return "暂无可用证据。";
        }
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < evidenceItems.size(); index++) {
            EvidenceItem item = evidenceItems.get(index);
            builder.append(index + 1)
                    .append(". [")
                    .append(item.sourceType())
                    .append("] ")
                    .append(item.sourceTitle())
                    .append(" -> ")
                    .append(item.snippet())
                    .append("\n");
        }
        return builder.toString();
    }

    private String renderSourcesDigest(List<EvidenceItem> evidenceItems) {
        if (evidenceItems.isEmpty()) {
            return "暂无来源。";
        }
        StringBuilder builder = new StringBuilder();
        for (EvidenceItem item : evidenceItems) {
            builder.append("- ")
                    .append(item.sourceTitle())
                    .append(item.pageNumber() == null ? "" : " p." + item.pageNumber())
                    .append(item.sourceUrl() == null ? "" : " (" + item.sourceUrl() + ")")
                    .append("\n");
        }
        return builder.toString();
    }

    private List<String> parseLines(String raw) {
        if (!StringUtils.hasText(raw)) {
            return List.of();
        }
        return raw.lines()
                .map(String::trim)
                .map(line -> line.replaceFirst("^[0-9]+[.)]\\s*", ""))
                .map(line -> line.replaceFirst("^[-*]\\s*", ""))
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
    }

    private String fallbackSummary(List<EvidenceItem> evidenceItems) {
        if (evidenceItems.isEmpty()) {
            return "当前缺少足够证据，建议补充知识库材料或联网来源。";
        }
        return fallbackSummaryFromDigest(renderEvidenceDigest(evidenceItems));
    }

    private String fallbackSummaryFromDigest(String digest) {
        if (!StringUtils.hasText(digest)) {
            return "当前缺少足够证据，建议补充知识库材料或联网来源。";
        }
        String[] lines = digest.split("\\R");
        return lines[0];
    }

    private String fallbackMarkdown(String topic, String analysis, String sourcesDigest) {
        return "## 执行摘要\n" + topic + " 的研究已完成初步整理。\n\n"
                + "## 主要发现\n" + analysis + "\n\n"
                + "## 数据支撑\n" + sourcesDigest + "\n\n"
                + "## 结论与建议\n建议结合高置信度来源继续复核关键结论。\n\n"
                + "## 参考来源\n" + sourcesDigest;
    }

    private String evidenceKey(EvidenceItem item) {
        return String.join("|",
                Objects.toString(item.sourceType(), ""),
                Objects.toString(item.sourceUrl(), ""),
                Objects.toString(item.fileName(), ""),
                Objects.toString(item.pageNumber(), ""),
                Objects.toString(item.snippet(), ""));
    }
}
