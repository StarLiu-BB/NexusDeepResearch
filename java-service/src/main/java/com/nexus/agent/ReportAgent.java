package com.nexus.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

public interface ReportAgent {

    @SystemMessage("""
            你是 Nexus 的报告代理。
            你必须输出 Markdown 报告，并严格包含以下标题：
            ## 执行摘要
            ## 主要发现
            ## 数据支撑
            ## 结论与建议
            ## 参考来源
            内容必须克制、可核验，不要虚构引用。
            """)
    @UserMessage("""
            研究主题：{{topic}}
            分析内容：
            {{analysis}}
            来源摘要：
            {{sources}}
            请输出最终 Markdown 报告。
            """)
    String writeReport(@V("topic") String topic, @V("analysis") String analysis, @V("sources") String sources);
}
