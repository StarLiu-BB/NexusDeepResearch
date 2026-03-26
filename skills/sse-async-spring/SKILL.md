---
name: sse-async-spring
description: "Use when implementing or reviewing Spring Boot async execution, SseEmitter lifecycle management, progress streaming, thread-pool configuration, or self-invocation safe Async service design."
---

# SSE + Async Spring

## Overview
Use this skill for long-running research tasks that need `@Async` execution and SSE progress feedback. It keeps task execution, emitter lifecycle, and failure handling consistent with the project's Spring-only async model.

## Use This Skill When
- Creating or refactoring `SseEmitter` management.
- Adding async task execution for research jobs.
- Designing progress event payloads or error events.
- Fixing thread-pool wiring or Spring AOP self-invocation issues.

## Core Workflow
1. Let the controller create or subscribe to the SSE stream, but keep emitter ownership in a dedicated service.
2. Put async entrypoints on a separate Spring service bean.
3. Catch all exceptions inside the async method, mark the task failed, emit an error event, and clean up resources.
4. Push progress after every meaningful stage, not only at start and finish.
5. Clean up emitters on completion, timeout, and error.

## Guardrails
- Use `SseEmitter`, not Spring WebFlux.
- Keep the timeout at 5 minutes unless a documented product requirement changes it.
- Manage emitters in `ConcurrentHashMap`, not a static global singleton.
- Thread pool settings should start at core 10, max 50, queue 100, with `CallerRunsPolicy`.
- Pair this skill with `$spring-boot-langchain4j` when async work wraps agent orchestration.

## References
- Read `references/lifecycle-and-threading.md` for emitter lifecycle, async service split, and event flow.
