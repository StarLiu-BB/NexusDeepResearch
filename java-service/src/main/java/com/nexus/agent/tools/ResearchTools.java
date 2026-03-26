package com.nexus.agent.tools;

import com.nexus.agent.ResearchTaskContextHolder;
import com.nexus.dto.SearchResult;
import com.nexus.service.DocumentSearchService;
import com.nexus.service.SseEmitterService;
import com.nexus.service.WebSearchService;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class ResearchTools {

    private static final Logger log = LoggerFactory.getLogger(ResearchTools.class);

    private final DocumentSearchService documentSearchService;
    private final WebSearchService webSearchService;
    private final SseEmitterService sseEmitterService;

    public ResearchTools(
            DocumentSearchService documentSearchService,
            WebSearchService webSearchService,
            SseEmitterService sseEmitterService
    ) {
        this.documentSearchService = documentSearchService;
        this.webSearchService = webSearchService;
        this.sseEmitterService = sseEmitterService;
    }

    @Tool("从本地知识库混合检索相关信息，使用HyDE+向量+BM25+重排序，优先使用此工具")
    public String searchKnowledgeBase(
            @P("检索关键词，应简洁具体") String query,
            @P("知识库ID") String kbId
    ) {
        String effectiveKbId = resolveKbId(kbId);
        if (!StringUtils.hasText(effectiveKbId)) {
            log.info("[Tool] searchKnowledgeBase skipped because kbId is unavailable");
            return "知识库ID未提供，跳过本地知识库检索。";
        }

        try {
            List<SearchResult> results = documentSearchService.hybridSearch(query, effectiveKbId, 5);
            if (results.isEmpty()) {
                return "No relevant knowledge base results found.";
            }

            StringBuilder builder = new StringBuilder();
            for (int index = 0; index < results.size(); index++) {
                SearchResult result = results.get(index);
                builder.append("[")
                        .append(index + 1)
                        .append("] score=")
                        .append(String.format(Locale.ROOT, "%.4f", result.score()))
                        .append("\n")
                        .append(result.text())
                        .append("\n\n");
            }
            log.info("[Tool] searchKnowledgeBase query={}, kbId={}, resultCount={}", query, effectiveKbId, results.size());
            return builder.toString();
        } catch (Exception exception) {
            log.warn("[Tool] searchKnowledgeBase failed for kbId={}", effectiveKbId, exception);
            return "知识库检索失败，可继续使用 searchWeb 补充信息。错误信息: " + sanitizeMessage(exception);
        }
    }

    @Tool("搜索互联网获取最新实时信息，适合查询新闻、数据、近期事件")
    public String searchWeb(
            @P("搜索关键词") String query,
            @P("返回条数，默认3") int maxResults
    ) {
        String result = webSearchService.searchWeb(query, maxResults);
        log.info("[Tool] searchWeb query={}, maxResults={}", query, maxResults);
        return result;
    }

    @Tool("向用户推送当前研究进度，每完成一个阶段必须调用")
    public String reportProgress(
            @P("当前进度描述") String message,
            @P("进度百分比0-100") int percentage
    ) {
        String taskId = ResearchTaskContextHolder.getTaskId();
        if (taskId == null || taskId.isBlank()) {
            log.warn("[Tool] reportProgress called without task context");
            return "No active task context.";
        }

        int normalizedPercentage = Math.max(0, Math.min(100, percentage));
        sseEmitterService.broadcast(taskId, message, normalizedPercentage);
        log.info("[Tool] reportProgress taskId={}, percentage={}, message={}", taskId, normalizedPercentage, message);
        return "Progress reported.";
    }

    private String resolveKbId(String kbId) {
        if (StringUtils.hasText(kbId) && !"null".equalsIgnoreCase(kbId) && !"unknown".equalsIgnoreCase(kbId)) {
            return kbId.trim();
        }
        return ResearchTaskContextHolder.getKbId();
    }

    private String sanitizeMessage(Exception exception) {
        String message = exception.getMessage();
        if (!StringUtils.hasText(message)) {
            return "unknown error";
        }
        return message.replaceAll("\\s+", " ").trim();
    }
}
