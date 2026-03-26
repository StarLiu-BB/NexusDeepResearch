# LangChain4j Patterns

## 1. Bean Wiring
- Keep agent creation in a dedicated config class, not scattered across controllers.
- If the agent bean is singleton and conversations are task-scoped, prefer `chatMemoryProvider(...)` over one shared `MessageWindowChatMemory` instance.
- Keep model selection, retry policy, and timeout configuration in Spring config, not inline in business services.

## 2. Agent Interface Pattern
```java
@AiService
public interface OrchestratorAgent {

    @SystemMessage("""
        You orchestrate the research workflow.
        Report stage progress clearly after each major step.
        Do not skip retrieval, validation, or report generation.
        """)
    String run(@UserMessage String question);
}
```

## 3. Builder Pattern
```java
AiServices.builder(OrchestratorAgent.class)
    .chatLanguageModel(chatModel)
    .tools(researchTools)
    .chatMemoryProvider(memoryId -> MessageWindowChatMemory.withMaxMessages(40))
    .build();
```

## 4. Tool Rules
- `@Tool` methods should delegate to normal services and downstream clients.
- Keep tool return values concise and task-oriented.
- Do not let tools mutate unrelated state or hide database transactions.

## 5. Orchestrator Rules
- The orchestrator owns stage boundaries such as retrieval, analysis, and report generation.
- Progress text should be stable enough to stream to SSE consumers.
- Missing information should be surfaced explicitly instead of guessed silently.

## 6. Common Pitfalls
- Shared chat memory across unrelated tasks.
- Prompt text duplicating business logic that should live in Java code.
- Controllers constructing agents directly.
- Tool classes becoming mini service layers.
