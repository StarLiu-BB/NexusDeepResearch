---
name: spring-boot-langchain4j
description: "Use when implementing or reviewing Java Spring Boot 3 plus LangChain4j code in Nexus DeepResearch, especially AiService agents, Tool methods, AiServices.builder wiring, chat memory, or multi-agent orchestration."
---

# Spring Boot + LangChain4j

## Overview
Use this skill for Java-side AI orchestration in Nexus DeepResearch. It keeps agent interfaces, tool wiring, memory setup, and orchestrator responsibilities consistent with the project's Spring Boot and LangChain4j rules.

## Use This Skill When
- Adding or refactoring code under Java-side `agent/`, `tool/`, `config/`, or AI-related `service/` packages.
- Defining `@AiService`, `@SystemMessage`, `@Tool`, or `AiServices.builder()` configuration.
- Deciding where prompts stop and where Java business logic begins.
- Reviewing agent memory scope, tool boundaries, or orchestrator responsibilities.

## Core Workflow
1. Keep business orchestration in Spring services and task-state services, not inside prompts.
2. Give each agent one clear responsibility and keep the orchestrator as the stage owner.
3. Put tool methods in `ResearchTools` or an equivalent stateless bean and let tools delegate to normal services.
4. Use `MessageWindowChatMemory` with a cap of 40 messages unless there is a strong, explicit reason to change it.
5. If the agent is a singleton bean and memory is task-scoped, prefer a memory provider instead of one shared memory instance.

## Guardrails
- `OrchestratorAgent` must include progress-reporting instructions in its system message.
- Tool methods should be narrow wrappers around application services, Python microservice calls, or search adapters.
- Do not hide business rules in prompt text when they belong in Java code.
- Do not let tool classes own transactions, task-state transitions, or SSE lifecycle.
- Pair this skill with `$sse-async-spring` if the change touches async execution or progress streaming.

## References
- Read `references/langchain4j-patterns.md` for wiring, memory, tool, and orchestrator patterns.
