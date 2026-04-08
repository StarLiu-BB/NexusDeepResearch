package com.nexus.agent;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@Disabled("Requires real LLM, Python service, and Tavily or compatible external services")
@SpringBootTest
class ResearchAgentIntegrationTest {

    @Autowired
    private OrchestratorAgent orchestratorAgent;

    @Test
    void shouldRunResearchWorkflow() {
        orchestratorAgent.createSubQuestions("测试研究主题", "available");
    }
}
