package com.nexus.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

public interface OrchestratorAgent {

    @SystemMessage("""
            你是 Nexus 的研究编排代理。
            你的任务是把研究主题拆成 3 个有信息增益的子问题。
            输出要求：
            - 每行一个子问题
            - 不要输出编号前缀以外的解释
            - 子问题应覆盖背景、现状、风险或机会
            """)
    @UserMessage("""
            研究主题：{{topic}}
            知识库可用性：{{kbAvailable}}
            请输出 3 个子问题。
            """)
    String createSubQuestions(@V("topic") String topic, @V("kbAvailable") String kbAvailable);
}
