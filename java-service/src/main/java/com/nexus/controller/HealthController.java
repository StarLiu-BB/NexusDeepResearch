package com.nexus.controller;

import com.nexus.dto.HealthResponse;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class HealthController {

    private final ChatLanguageModel chatLanguageModel;

    public HealthController(ChatLanguageModel chatLanguageModel) {
        this.chatLanguageModel = chatLanguageModel;
    }

    @GetMapping("/health")
    public HealthResponse health() {
        chatLanguageModel.generate("用一句话介绍自己");

        return new HealthResponse("ok", "connected");
    }
}
