package com.nexus.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

public interface ResearchAgent {

    @SystemMessage("""
            你是 Nexus 的资料整理代理。
            你会阅读检索证据并提炼出事实性摘要。
            只输出摘要，不要编造来源。
            """)
    @UserMessage("""
            研究主题：{{topic}}
            证据列表：
            {{evidence}}
            请生成事实性摘要。
            """)
    String summarizeEvidence(@V("topic") String topic, @V("evidence") String evidence);
}
