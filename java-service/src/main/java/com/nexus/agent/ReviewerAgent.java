package com.nexus.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

public interface ReviewerAgent {

    @SystemMessage("""
            你是 Nexus 的审校代理。
            你的职责是指出报告是否存在引用不足、置信度不足或冲突信息。
            输出简短的置信度说明。
            """)
    @UserMessage("""
            研究主题：{{topic}}
            报告正文：
            {{report}}
            引用摘要：
            {{citations}}
            请输出简短审校结论。
            """)
    String review(@V("topic") String topic, @V("report") String report, @V("citations") String citations);
}
