import { useAppStore } from "../store/appStore";
import type {
  AdminHealthResponse,
  AuthRequest,
  AuthResponse,
  CreateKnowledgeBaseResponse,
  CreateTaskResponse,
  HealthResponse,
  KnowledgeBaseResponse,
  KnowledgeDocumentResponse,
  PageResponse,
  ReportCitationResponse,
  ResearchTaskResponse,
  TaskEventResponse,
  UploadDocumentResponse,
  UserProfileResponse
} from "./types";

const apiBaseUrl = import.meta.env.VITE_API_BASE_URL || "/api";
const javaOrigin = import.meta.env.VITE_JAVA_ORIGIN || "http://127.0.0.1:8080";
const pythonOrigin = import.meta.env.VITE_PYTHON_ORIGIN;

function buildApiUrl(path: string) {
  return `${apiBaseUrl}${path}`;
}

function buildJavaUrl(path: string) {
  if (import.meta.env.DEV) {
    return buildApiUrl(path);
  }
  return `${javaOrigin}${buildApiUrl(path)}`;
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

function authHeaders(): HeadersInit {
  const token = useAppStore.getState().accessToken;
  return token ? { Authorization: `Bearer ${token}` } : {};
}

async function parseBody(response: Response) {
  const contentType = response.headers.get("content-type") || "";
  if (contentType.includes("application/json")) {
    return (await response.json()) as unknown;
  }
  return await response.text();
}

async function request<T>(path: string, options: RequestInit = {}, useAuth = true): Promise<T> {
  const headers = new Headers(options.headers || {});
  if (useAuth) {
    const auth = authHeaders();
    for (const [key, value] of Object.entries(auth)) {
      headers.set(key, value);
    }
  }

  const response = await fetch(buildJavaUrl(path), {
    ...options,
    headers
  });
  const body = await parseBody(response);

  if (!response.ok) {
    const payload = typeof body === "object" && body !== null ? (body as Record<string, unknown>) : null;
    const message =
      (payload?.error as string | undefined) ||
      (payload?.message as string | undefined) ||
      response.statusText ||
      "请求失败";
    throw new Error(message);
  }

  return body as T;
}

export async function register(payload: AuthRequest) {
  return request<AuthResponse>("/v1/auth/register", {
    method: "POST",
    headers: {
      "Content-Type": "application/json"
    },
    body: JSON.stringify(payload)
  }, false);
}

export async function login(payload: AuthRequest) {
  return request<AuthResponse>("/v1/auth/login", {
    method: "POST",
    headers: {
      "Content-Type": "application/json"
    },
    body: JSON.stringify(payload)
  }, false);
}

export async function fetchMe() {
  return request<UserProfileResponse>("/v1/auth/me");
}

export async function fetchJavaHealth() {
  return request<HealthResponse>("/v1/health", {}, false);
}

export async function fetchPythonHealth() {
  const response = await fetch(buildPythonHealthUrl());
  const body = await parseBody(response);
  if (!response.ok) {
    const payload = typeof body === "object" && body !== null ? (body as Record<string, unknown>) : null;
    throw new Error((payload?.message as string | undefined) || response.statusText || "Python 服务不可用");
  }
  return body as HealthResponse;
}

export async function fetchAdminHealth() {
  return request<AdminHealthResponse>("/v1/admin/health");
}

export async function fetchKnowledgeBases() {
  return request<KnowledgeBaseResponse[]>("/v1/knowledge-bases");
}

export async function createKnowledgeBase(name: string) {
  const userId = useAppStore.getState().user?.userId;
  return request<CreateKnowledgeBaseResponse>("/v1/knowledge-bases", {
    method: "POST",
    headers: {
      "Content-Type": "application/json"
    },
    body: JSON.stringify({ name, userId })
  });
}

export async function fetchKnowledgeDocuments(kbId: string) {
  return request<KnowledgeDocumentResponse[]>(`/v1/knowledge-bases/${kbId}/docs`);
}

export async function uploadKnowledgeDocument(kbId: string, file: File) {
  const formData = new FormData();
  formData.append("file", file);
  return request<UploadDocumentResponse>(`/v1/knowledge-bases/${kbId}/docs`, {
    method: "POST",
    body: formData
  });
}

export async function retryKnowledgeDocument(kbId: string, docId: string) {
  return request<KnowledgeDocumentResponse>(`/v1/knowledge-bases/${kbId}/docs/${docId}/retry`, {
    method: "POST"
  });
}

export async function deleteKnowledgeDocument(kbId: string, docId: string) {
  return request<{ status: string }>(`/v1/knowledge-bases/${kbId}/docs/${docId}`, {
    method: "DELETE"
  });
}

export async function rebuildKnowledgeBase(kbId: string) {
  return request<{ status: string; requeued: number }>(`/v1/knowledge-bases/${kbId}/rebuild`, {
    method: "POST"
  });
}

export async function fetchTasks(params: { page?: number; size?: number; status?: string; keyword?: string } = {}) {
  const search = new URLSearchParams();
  search.set("page", String(params.page ?? 0));
  search.set("size", String(params.size ?? 12));
  if (params.status) {
    search.set("status", params.status);
  }
  if (params.keyword) {
    search.set("keyword", params.keyword);
  }
  return request<PageResponse<ResearchTaskResponse>>(`/v1/tasks?${search.toString()}`);
}

export async function createResearchTask(topic: string, kbId: string | null) {
  const userId = useAppStore.getState().user?.userId;
  return request<CreateTaskResponse>("/v1/tasks", {
    method: "POST",
    headers: {
      "Content-Type": "application/json"
    },
    body: JSON.stringify({ topic, kbId, userId })
  });
}

export async function fetchTask(taskId: string) {
  return request<ResearchTaskResponse>(`/v1/tasks/${taskId}`);
}

export async function fetchTaskEvents(taskId: string, afterEventId?: number | null) {
  const suffix = afterEventId ? `?afterEventId=${afterEventId}` : "";
  return request<TaskEventResponse[]>(`/v1/tasks/${taskId}/events${suffix}`);
}

export async function fetchTaskCitations(taskId: string) {
  return request<ReportCitationResponse[]>(`/v1/tasks/${taskId}/citations`);
}

export async function cancelTask(taskId: string) {
  return request<ResearchTaskResponse>(`/v1/tasks/${taskId}/cancel`, {
    method: "POST"
  });
}

export async function retryTask(taskId: string) {
  return request<ResearchTaskResponse>(`/v1/tasks/${taskId}/retry`, {
    method: "POST"
  });
}

export function buildTaskStreamUrl(taskId: string) {
  const token = useAppStore.getState().accessToken;
  const base = buildJavaUrl(`/v1/tasks/${taskId}/stream`);
  if (!token) {
    return base;
  }
  const separator = base.includes("?") ? "&" : "?";
  return `${base}${separator}access_token=${encodeURIComponent(token)}`;
}

export async function downloadReport(reportId: string, format: "markdown" | "pdf") {
  const response = await fetch(buildJavaUrl(`/v1/reports/${reportId}/export?format=${format}`), {
    headers: authHeaders()
  });
  if (!response.ok) {
    const body = await parseBody(response);
    const payload = typeof body === "object" && body !== null ? (body as Record<string, unknown>) : null;
    throw new Error((payload?.message as string | undefined) || response.statusText || "导出失败");
  }
  const blob = await response.blob();
  const disposition = response.headers.get("content-disposition") || "";
  const fileNameMatch = disposition.match(/filename="?([^\"]+)"?/i);
  return {
    blob,
    fileName: fileNameMatch?.[1] || `research-report.${format === "pdf" ? "pdf" : "md"}`
  };
}
