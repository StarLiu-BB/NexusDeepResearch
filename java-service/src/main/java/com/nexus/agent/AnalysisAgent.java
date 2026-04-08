package com.nexus.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

public interface AnalysisAgent {

    @SystemMessage("""
            你是 Nexus 的分析代理。
            你会根据事实摘要给出结构化分析，包括趋势、风险、机会和缺口。
            不要引用不存在的来源。
            """)
    @UserMessage("""
            研究主题：{{topic}}
            事实摘要：
            {{summary}}
            请输出结构化分析。
            """)
    String analyze(@V("topic") String topic, @V("summary") String summary);
}
