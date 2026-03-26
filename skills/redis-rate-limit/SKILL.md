---
name: redis-rate-limit
description: "Use when implementing per-user research-task rate limits with Redis, especially token bucket logic, Lua atomics, Spring Data Redis wiring, and HTTP 429 response behavior."
---

# Redis Rate Limit

## Overview
Use this skill for the Redis-backed quota layer around research-task creation. It keeps the project's token-bucket design atomic, predictable, and easy to surface through HTTP 429 responses.

## Use This Skill When
- Implementing or reviewing rate limits for `POST /api/v1/tasks`.
- Designing Redis keys, token-bucket state, or Lua scripts.
- Mapping rate-limit denial to API responses.
- Externalizing per-user quota configuration.

## Core Workflow
1. Key the bucket by user identity and request category.
2. Use a Lua script for refill plus consume so the operation is atomic.
3. Return allowance, remaining tokens, and retry-after information from the script.
4. Deny requests with HTTP 429 and a clear message when the bucket is empty.
5. Keep limits configurable instead of hardcoding them into controllers.

## Guardrails
- The project rule is 5 research-task requests per user per minute.
- The algorithm is token bucket, not fixed-window counters.
- Avoid multi-step `GET` then `SET` implementations that can race under load.
- Pair this skill with `$sse-async-spring` only if quota decisions affect async task admission flow.

## References
- Read `references/token-bucket.md` for key design, Lua contract, and Spring integration notes.
