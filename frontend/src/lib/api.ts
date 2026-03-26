import type {
  CreateKnowledgeBaseResponse,
  CreateTaskResponse,
  HealthResponse,
  PageResponse,
  ResearchTaskResponse,
  UploadDocumentResponse
} from "./types";

const apiBaseUrl = import.meta.env.VITE_API_BASE_URL || "/api";
const javaOrigin = import.meta.env.VITE_JAVA_ORIGIN || "http://127.0.0.1:8080";
const pythonOrigin = import.meta.env.VITE_PYTHON_ORIGIN;

function buildApiUrl(path: string) {
  return `${apiBaseUrl}${path}`;
}

function buildPythonHealthUrl() {
  if (import.meta.env.DEV) {
    return "/python-api/health";
  }

  if (pythonOrigin) {
    return `${pythonOrigin}/api/health`;
  }

  const host = window.location.hostname || "127.0.0.1";
  return `${window.location.protocol}//${host}:8002/api/health`;
}

async function parseResponse<T>(response: Response): Promise<T> {
  if (!response.ok) {
    let message = "请求失败";
    try {
      const body = await response.json();
      message = body.error || body.message || message;
    } catch {
      message = response.statusText || message;
    }
    throw new Error(message);
  }

  return (await response.json()) as T;
}

export async function fetchJavaHealth() {
  const response = await fetch(buildApiUrl("/v1/health"));
  return parseResponse<HealthResponse>(response);
}

export async function fetchPythonHealth() {
  const response = await fetch(buildPythonHealthUrl());
  return parseResponse<HealthResponse>(response);
}

export async function fetchRecentTasks(page = 0, size = 8) {
  const response = await fetch(buildApiUrl(`/v1/tasks?page=${page}&size=${size}`));
  return parseResponse<PageResponse<ResearchTaskResponse>>(response);
}

export async function fetchTask(taskId: string) {
  const response = await fetch(buildApiUrl(`/v1/tasks/${taskId}`));
  return parseResponse<ResearchTaskResponse>(response);
}

export async function createKnowledgeBase(userId: string, name: string) {
  const response = await fetch(buildApiUrl("/v1/knowledge-bases"), {
    method: "POST",
    headers: {
      "Content-Type": "application/json"
    },
    body: JSON.stringify({
      userId,
      name
    })
  });

  return parseResponse<CreateKnowledgeBaseResponse>(response);
}

export async function uploadKnowledgeDocument(kbId: string, file: File) {
  const formData = new FormData();
  formData.append("file", file);

  const response = await fetch(buildApiUrl(`/v1/knowledge-bases/${kbId}/docs`), {
    method: "POST",
    body: formData
  });

  return parseResponse<UploadDocumentResponse>(response);
}

export async function createResearchTask(topic: string, kbId: string | null, userId: string) {
  const response = await fetch(buildApiUrl("/v1/tasks"), {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "X-User-Id": userId
    },
    body: JSON.stringify({
      topic,
      kbId,
      userId
    })
  });

  return parseResponse<CreateTaskResponse>(response);
}

export function buildTaskStreamUrl(taskId: string) {
  if (import.meta.env.DEV) {
    return `${buildApiUrl(`/v1/tasks/${taskId}/stream`)}`;
  }

  return `${javaOrigin}${buildApiUrl(`/v1/tasks/${taskId}/stream`)}`;
}
