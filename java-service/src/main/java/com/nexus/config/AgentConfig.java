package com.nexus.config;

import com.nexus.agent.OrchestratorAgent;
import com.nexus.agent.ResearchTaskContextHolder;
import com.nexus.agent.tools.ResearchTools;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.service.AiServices;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgentConfig {

    @Bean
    public OrchestratorAgent orchestratorAgent(
            ChatLanguageModel chatLanguageModel,
            ResearchTools researchTools
    ) {
        OrchestratorAgent delegate = AiServices.builder(OrchestratorAgent.class)
                .chatLanguageModel(chatLanguageModel)
                .chatMemoryProvider(memoryId -> MessageWindowChatMemory.withMaxMessages(40))
                .tools(researchTools)
                .build();

        return new OrchestratorAgent() {
            @Override
            public String research(String sessionId, String topic, String kbId) {
                String safeKbId = kbId == null ? "" : kbId;
                ResearchTaskContextHolder.setContext(sessionId, safeKbId);
                try {
                    return delegate.research(sessionId, topic, safeKbId);
                } finally {
                    ResearchTaskContextHolder.clear();
                }
            }
        };
    }
}
