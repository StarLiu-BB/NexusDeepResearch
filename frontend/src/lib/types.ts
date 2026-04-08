export type TaskStatus =
  | "PENDING"
  | "RUNNING"
  | "RETRIEVING"
  | "ANALYZING"
  | "GENERATING_REPORT"
  | "COMPLETED"
  | "FAILED"
  | "CANCELED"
  | "TIMEOUT"
  | "RETRYING";

export type TaskPhase = TaskStatus;

export type TaskStreamEventName = "progress" | "completed" | "error" | "heartbeat";

export type KnowledgeDocumentStatus = "UPLOADED" | "PROCESSING" | "READY" | "FAILED" | "DELETED";

export interface UserProfileResponse {
  userId: string;
  username: string;
  displayName: string;
  role: "USER" | "ADMIN";
}

export interface AuthRequest {
  username: string;
  password: string;
  displayName?: string;
}

export interface AuthResponse {
  accessToken: string;
  expiresAt: string;
  user: UserProfileResponse;
}

export interface HealthResponse {
  status: string;
  llm?: string;
  model?: string;
  milvus?: string;
  reranker?: string;
}

export interface AdminHealthResponse {
  status: string;
  javaService: string;
  pythonService: string;
  mysql: string;
  redis: string;
  milvus: string;
  activeEmitters: number;
  queuedTasks: number;
}

export interface CreateKnowledgeBaseResponse {
  kbId: string;
  name: string;
  createdAt: string;
}

export interface KnowledgeBaseResponse {
  kbId: string;
  name: string;
  createdAt: string;
}

export interface KnowledgeDocumentResponse {
  docId: string;
  kbId: string;
  filename: string;
  status: KnowledgeDocumentStatus;
  chunksCount: number;
  pageCount: number | null;
  fileSize: number | null;
  indexVersion: number | null;
  sourceType: string | null;
  sourceUrl: string | null;
  errorMessage: string | null;
  createdAt: string;
  updatedAt: string;
  lastIndexedAt: string | null;
}

export interface UploadDocumentResponse {
  docId: string;
  status: KnowledgeDocumentStatus;
  chunksCount: number;
  duplicate: boolean;
  message: string;
  indexVersion: number | null;
}

export interface CreateTaskResponse {
  taskId: string;
  status: TaskStatus;
  phase: TaskPhase;
  progress: number;
  createdAt: string;
  streamUrl: string;
  traceId: string;
}

export interface ResearchTaskResponse {
  taskId: string;
  topic: string;
  kbId: string | null;
  userId: string;
  status: TaskStatus;
  phase: TaskPhase;
  progress: number;
  traceId: string;
  errorCode: string | null;
  errorMessage: string | null;
  reportId: string | null;
  report: string | null;
  retryCount: number;
  cancelRequested: boolean;
  createdAt: string;
  updatedAt: string;
  startedAt: string | null;
  completedAt: string | null;
}

export interface TaskEventResponse {
  eventId: number | null;
  taskId: string;
  eventType: TaskStreamEventName;
  status: TaskStatus;
  phase: TaskPhase;
  progress: number;
  message: string;
  traceId: string;
  timestamp: string;
  data: Record<string, unknown>;
}

export interface ReportCitationResponse {
  citationId: string;
  sectionName: string;
  claimText: string;
  sourceType: string;
  sourceTitle: string | null;
  fileName: string | null;
  pageNumber: number | null;
  sourceUrl: string | null;
  snippet: string | null;
  confidence: number | null;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
}
