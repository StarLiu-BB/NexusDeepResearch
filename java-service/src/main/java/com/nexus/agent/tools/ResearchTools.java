package com.nexus.agent.tools;

import com.nexus.dto.SearchResult;
import com.nexus.service.DocumentSearchService;
import com.nexus.service.WebSearchService;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class ResearchTools {

    private final DocumentSearchService documentSearchService;
    private final WebSearchService webSearchService;

    public ResearchTools(DocumentSearchService documentSearchService, WebSearchService webSearchService) {
        this.documentSearchService = documentSearchService;
        this.webSearchService = webSearchService;
    }

    @Tool("从知识库执行混合检索")
    public String searchKnowledgeBase(@P("检索词") String query, @P("知识库ID") String kbId) {
        if (!StringUtils.hasText(kbId)) {
            return "知识库 ID 未提供";
        }
        List<SearchResult> results = documentSearchService.hybridSearch(query, kbId, 5);
        if (results.isEmpty()) {
            return "未命中知识库结果";
        }
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < results.size(); index++) {
            SearchResult result = results.get(index);
            builder.append(index + 1)
                    .append(". score=")
                    .append(String.format(Locale.ROOT, "%.4f", result.score()))
                    .append(" ")
                    .append(result.text())
                    .append("\n");
        }
        return builder.toString();
    }

    @Tool("执行互联网搜索")
    public String searchWeb(@P("检索词") String query, @P("数量") int maxResults) {
        return webSearchService.search(query, maxResults).stream()
                .map(item -> item.title() + "\n" + item.url() + "\n" + item.content())
                .reduce((left, right) -> left + "\n\n" + right)
                .orElse("无搜索结果");
    }

    @Tool("报告进度")
    public String reportProgress(@P("消息") String message, @P("百分比") int percentage) {
        return "Progress acknowledged: " + message + " (" + percentage + "%)";
    }
}
