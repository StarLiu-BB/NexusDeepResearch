# Lifecycle and Threading

## 1. Responsibility Split
- Controller: accepts requests and exposes the stream endpoint.
- `SseService`: creates, stores, sends, and removes emitters.
- `AsyncResearchService`: owns the `@Async` entrypoint and stage execution.
- `TaskService`: persists task status and final report state.

## 2. Emitter Lifecycle
- Use a `ConcurrentHashMap<taskId, SseEmitter>` or equivalent.
- Register cleanup callbacks for `onCompletion`, `onTimeout`, and `onError`.
- Always remove the emitter from the registry after terminal events.

## 3. Async Contract
- `@Async` must live on a separate bean from the caller.
- Catch every exception inside the async entrypoint.
- On failure: log, update task status to `FAILED`, emit an error event, then clean up.

## 4. Thread Pool Baseline
- core pool size: 10
- max pool size: 50
- queue capacity: 100
- rejection policy: `CallerRunsPolicy`

## 5. Event Flow
- task created
- retrieval started
- retrieval finished
- analysis started
- report generation started
- completed or failed

Push a clear progress event at each stage boundary so the client never waits silently for long periods.

## 6. Common Pitfalls
- Calling an `@Async` method from the same class.
- Forgetting emitter cleanup on timeout.
- Updating task state without sending the matching SSE event.
- Sending one giant final event instead of streaming intermediate progress.
