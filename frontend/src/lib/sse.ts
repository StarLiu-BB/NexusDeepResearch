import { buildTaskStreamUrl } from "./api";
import type { TaskEventResponse, TaskStreamEventName } from "./types";

interface SubscribeHandlers {
  onEvent: (name: TaskStreamEventName, payload: TaskEventResponse) => void;
  onTransportError: () => void;
}

function isMessageEvent(event: Event): event is MessageEvent<string> {
  return "data" in event;
}

export function subscribeToTaskStream(taskId: string, handlers: SubscribeHandlers) {
  const source = new EventSource(buildTaskStreamUrl(taskId));

  const consume = (name: TaskStreamEventName) => (event: Event) => {
    if (!isMessageEvent(event) || typeof event.data !== "string" || !event.data) {
      if (name === "error") {
        handlers.onTransportError();
      }
      return;
    }

    try {
      const payload = JSON.parse(event.data) as TaskEventResponse;
      handlers.onEvent(name, payload);
    } catch {
      if (name === "error") {
        handlers.onTransportError();
      }
    }
  };

  source.addEventListener("progress", consume("progress"));
  source.addEventListener("completed", consume("completed"));
  source.addEventListener("error", consume("error"));
  source.addEventListener("heartbeat", consume("heartbeat"));

  source.onerror = () => {
    handlers.onTransportError();
    source.close();
  };

  return () => {
    source.close();
  };
}
