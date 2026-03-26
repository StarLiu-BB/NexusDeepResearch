import { buildTaskStreamUrl } from "./api";
import type { TaskStreamEvent, TaskStreamEventName } from "./types";

interface SubscribeHandlers {
  onEvent: (name: TaskStreamEventName, payload: TaskStreamEvent) => void;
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
      const payload = JSON.parse(event.data) as TaskStreamEvent;
      handlers.onEvent(name, payload);
    } catch {
      if (name === "error") {
        handlers.onTransportError();
      }
    }
  };

  source.addEventListener("progress", consume("progress"));
  source.addEventListener("complete", consume("complete"));
  source.addEventListener("error", consume("error"));

  source.onerror = () => {
    handlers.onTransportError();
    source.close();
  };

  return () => {
    source.close();
  };
}
