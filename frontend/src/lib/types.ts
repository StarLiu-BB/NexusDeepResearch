export type TaskStatus = "PENDING" | "RUNNING" | "COMPLETED" | "FAILED";

export type TaskStreamEventName = "progress" | "complete" | "error";

export interface TaskStreamEvent {
  message: string;
  percentage: number;
  timestamp: string;
}

export interface StoredKnowledgeBase {
  kbId: string;
  name: string;
  userId: string;
  createdAt: string;
}

export interface HealthResponse {
  status: string;
  llm?: string;
  model?: string;
}

export interface CreateKnowledgeBaseResponse {
  kbId: string;
}

export interface UploadDocumentResponse {
  docId: string;
  status: string;
  chunksCount: number;
  duplicate: boolean;
}

export interface CreateTaskResponse {
  taskId: string;
  status: TaskStatus;
}

export interface ResearchTaskResponse {
  taskId: string;
  topic: string;
  kbId: string | null;
  userId: string;
  status: TaskStatus;
  report: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
}
