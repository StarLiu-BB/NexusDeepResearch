import type {
  KnowledgeDocumentStatus,
  ReportCitationResponse,
  ResearchTaskResponse,
  TaskPhase,
  TaskStatus
} from "./types";

export function formatDateTime(value?: string | null) {
  if (!value) {
    return "-";
  }

  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return value;
  }

  return new Intl.DateTimeFormat("zh-CN", {
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit"
  }).format(date);
}

export function formatFullDateTime(value?: string | null) {
  if (!value) {
    return "-";
  }

  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return value;
  }

  return new Intl.DateTimeFormat("zh-CN", {
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit"
  }).format(date);
}

export function formatFileSize(value?: number | null) {
  if (!value || value <= 0) {
    return "-";
  }

  const units = ["B", "KB", "MB", "GB"];
  let size = value;
  let unitIndex = 0;

  while (size >= 1024 && unitIndex < units.length - 1) {
    size /= 1024;
    unitIndex += 1;
  }

  return `${size.toFixed(size >= 10 || unitIndex === 0 ? 0 : 1)} ${units[unitIndex]}`;
}

export function compactText(value: string | null | undefined, limit = 140) {
  if (!value) {
    return "";
  }

  if (value.length <= limit) {
    return value;
  }

  return `${value.slice(0, limit).trim()}...`;
}

export function taskStatusLabel(status?: TaskStatus | null) {
  switch (status) {
    case "PENDING":
      return "待调度";
    case "RUNNING":
      return "执行中";
    case "RETRIEVING":
      return "检索中";
    case "ANALYZING":
      return "分析中";
    case "GENERATING_REPORT":
      return "生成报告";
    case "COMPLETED":
      return "已完成";
    case "FAILED":
      return "失败";
    case "CANCELED":
      return "已取消";
    case "TIMEOUT":
      return "超时";
    case "RETRYING":
      return "重试中";
    default:
      return "未知状态";
  }
}

export function taskPhaseLabel(phase?: TaskPhase | null) {
  return taskStatusLabel(phase ?? undefined);
}

export function taskTone(status?: TaskStatus | null) {
  switch (status) {
    case "COMPLETED":
      return "success";
    case "FAILED":
    case "TIMEOUT":
    case "CANCELED":
      return "danger";
    case "RUNNING":
    case "RETRIEVING":
    case "ANALYZING":
    case "GENERATING_REPORT":
    case "RETRYING":
      return "active";
    case "PENDING":
      return "warning";
    default:
      return "muted";
  }
}

export function documentStatusLabel(status?: KnowledgeDocumentStatus | null) {
  switch (status) {
    case "UPLOADED":
      return "已上传";
    case "PROCESSING":
      return "处理中";
    case "READY":
      return "可检索";
    case "FAILED":
      return "失败";
    case "DELETED":
      return "已删除";
    default:
      return "未知";
  }
}

export function documentTone(status?: KnowledgeDocumentStatus | null) {
  switch (status) {
    case "READY":
      return "success";
    case "FAILED":
    case "DELETED":
      return "danger";
    case "UPLOADED":
    case "PROCESSING":
      return "warning";
    default:
      return "muted";
  }
}

export function citationTitle(citation: ReportCitationResponse) {
  return citation.sourceTitle || citation.fileName || citation.sourceUrl || "未命名来源";
}

export function reportSummary(task: ResearchTaskResponse | null | undefined) {
  if (!task?.report) {
    return "";
  }

  const line = task.report
    .split("\n")
    .map((item) => item.trim())
    .find((item) => Boolean(item) && !item.startsWith("#"));

  return line || compactText(task.report, 180);
}
