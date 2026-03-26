# Token Bucket

## 1. Required Behavior
- Limit: 5 research-task requests per user per minute.
- Decision point: before creating the async research task.
- Denial response: HTTP 429 with a clear error message and retry guidance when available.

## 2. Suggested Redis Key
- Key pattern: `rate_limit:research:{userId}`
- Stored state:
  - `tokens`
  - `last_refill_ms`

## 3. Lua Script Contract
Pass:
- bucket capacity
- refill rate in tokens per millisecond
- current time in milliseconds
- requested token count

Return:
- allowed flag
- remaining tokens
- retry-after milliseconds

Atomic refill plus consume is the main reason to use Lua here.

## 4. Refill Logic
- Start with capacity 5.
- Refill at `5 / 60000` tokens per millisecond.
- On each request:
  - compute elapsed time
  - refill up to capacity
  - if at least one token remains, consume one and allow
  - otherwise deny and compute retry-after

## 5. Spring Integration
- Register the Lua script as a Redis script bean.
- Call it from a small rate-limit service before task creation.
- Convert denial into HTTP 429 rather than a generic 500.
- Keep the limit values configurable in properties.

## 6. Common Pitfalls
- Non-atomic `GET` plus `SET` logic.
- Using application-server time inconsistently across nodes.
- Returning 429 without retry-after context.
- Hardcoding the limit in controllers instead of configuration.
