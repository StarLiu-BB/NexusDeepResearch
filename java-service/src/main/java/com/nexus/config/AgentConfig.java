package com.nexus.config;

import com.nexus.agent.AnalysisAgent;
import com.nexus.agent.OrchestratorAgent;
import com.nexus.agent.ReportAgent;
import com.nexus.agent.ResearchAgent;
import com.nexus.agent.ReviewerAgent;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.service.AiServices;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgentConfig {

    @Bean
    public OrchestratorAgent orchestratorAgent(ChatLanguageModel chatLanguageModel) {
        return AiServices.builder(OrchestratorAgent.class)
                .chatLanguageModel(chatLanguageModel)
                .chatMemoryProvider(memoryId -> MessageWindowChatMemory.withMaxMessages(20))
                .build();
    }

    @Bean
    public ResearchAgent researchAgent(ChatLanguageModel chatLanguageModel) {
        return AiServices.builder(ResearchAgent.class)
                .chatLanguageModel(chatLanguageModel)
                .chatMemoryProvider(memoryId -> MessageWindowChatMemory.withMaxMessages(20))
                .build();
    }

    @Bean
    public AnalysisAgent analysisAgent(ChatLanguageModel chatLanguageModel) {
        return AiServices.builder(AnalysisAgent.class)
                .chatLanguageModel(chatLanguageModel)
                .chatMemoryProvider(memoryId -> MessageWindowChatMemory.withMaxMessages(20))
                .build();
    }

    @Bean
    public ReportAgent reportAgent(ChatLanguageModel chatLanguageModel) {
        return AiServices.builder(ReportAgent.class)
                .chatLanguageModel(chatLanguageModel)
                .chatMemoryProvider(memoryId -> MessageWindowChatMemory.withMaxMessages(20))
                .build();
    }

    @Bean
    public ReviewerAgent reviewerAgent(ChatLanguageModel chatLanguageModel) {
        return AiServices.builder(ReviewerAgent.class)
                .chatLanguageModel(chatLanguageModel)
                .chatMemoryProvider(memoryId -> MessageWindowChatMemory.withMaxMessages(20))
                .build();
    }
}
