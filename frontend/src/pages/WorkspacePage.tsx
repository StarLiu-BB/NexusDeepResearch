import { useEffect, useMemo, useState } from "react";
import type { ChangeEvent, FormEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import ReactMarkdown from "react-markdown";
import { Link } from "react-router-dom";
import DeepSpaceScene from "../components/space/DeepSpaceScene";
import {
  createKnowledgeBase,
  createResearchTask,
  fetchRecentTasks,
  fetchTask,
  uploadKnowledgeDocument
} from "../lib/api";
import { subscribeToTaskStream } from "../lib/sse";
import type {
  ResearchTaskResponse,
  StoredKnowledgeBase,
  TaskStatus,
  TaskStreamEvent,
  TaskStreamEventName
} from "../lib/types";
import { useAppStore } from "../store/appStore";
import styles from "./WorkspacePage.module.css";

interface TimelineEntry extends TaskStreamEvent {
  id: string;
  type: TaskStreamEventName;
}

function sanitizeReport(report: string | null) {
  if (!report) {
    return "";
  }

  return report.replace(/^reportProgress\(.+\)\s*/gm, "").trim();
}

function statusLabel(status: TaskStatus | null) {
  switch (status) {
    case "PENDING":
      return "排队中";
    case "RUNNING":
      return "研究进行中";
    case "COMPLETED":
      return "已完成";
    case "FAILED":
      return "执行失败";
    default:
      return "尚未启动";
  }
}

function statusTone(status: TaskStatus | null) {
  switch (status) {
    case "RUNNING":
      return "active";
    case "COMPLETED":
      return "success";
    case "FAILED":
      return "danger";
    default:
      return "muted";
  }
}

function statusProgress(status: TaskStatus | null) {
  switch (status) {
    case "PENDING":
      return 8;
    case "RUNNING":
      return 52;
    case "COMPLETED":
    case "FAILED":
      return 100;
    default:
      return 0;
  }
}

function makeTimelineEntry(type: TaskStreamEventName, payload: TaskStreamEvent): TimelineEntry {
  return {
    id: `${type}-${payload.timestamp}-${payload.percentage}`,
    type,
    ...payload
  };
}

function summarizeTask(task: ResearchTaskResponse): TaskStreamEvent {
  return {
    message:
      task.status === "COMPLETED"
        ? "研究任务已完成，报告已准备好。"
        : task.status === "FAILED"
          ? "研究任务失败，请检查错误摘要。"
          : task.status === "RUNNING"
            ? "研究任务正在推进，等待新的阶段更新。"
            : "研究任务已创建，正在排队调度。",
    percentage: statusProgress(task.status),
    timestamp: task.updatedAt
  };
}

function streamLabel(type: TaskStreamEventName) {
  switch (type) {
    case "progress":
      return "阶段";
    case "complete":
      return "完成";
    case "error":
      return "异常";
  }
}

function extractSummary(report: string | null) {
  const cleaned = sanitizeReport(report);
  if (!cleaned) {
    return "";
  }

  const line = cleaned
    .split("\n")
    .map((item) => item.trim())
    .find((item) => item && !item.startsWith("##"));

  return line || cleaned.slice(0, 120);
}

function buildReportOutline(report: string | null) {
  return sanitizeReport(report)
    .split("\n")
    .map((item) => item.trim())
    .filter((item) => item.startsWith("##"))
    .map((item) => item.replace(/^##\s*/, ""));
}

export default function WorkspacePage() {
  const queryClient = useQueryClient();
  const userId = useAppStore((state) => state.userId);
  const ensureUserId = useAppStore((state) => state.ensureUserId);
  const setUserId = useAppStore((state) => state.setUserId);
  const activeTaskId = useAppStore((state) => state.activeTaskId);
  const setActiveTaskId = useAppStore((state) => state.setActiveTaskId);
  const knowledgeBasesByUser = useAppStore((state) => state.knowledgeBasesByUser);
  const addKnowledgeBase = useAppStore((state) => state.addKnowledgeBase);

  const [editableUserId, setEditableUserId] = useState("");
  const [kbName, setKbName] = useState("");
  const [selectedKbId, setSelectedKbId] = useState("");
  const [topic, setTopic] = useState("");
  const [documentMessage, setDocumentMessage] = useState<string | null>(null);
  const [workspaceMessage, setWorkspaceMessage] = useState<string | null>(null);
  const [progress, setProgress] = useState(0);
  const [timeline, setTimeline] = useState<TimelineEntry[]>([]);
  const [usePollingFallback, setUsePollingFallback] = useState(false);

  useEffect(() => {
    ensureUserId();
  }, [ensureUserId]);

  useEffect(() => {
    setEditableUserId(userId);
  }, [userId]);

  const knowledgeBases = useMemo(() => knowledgeBasesByUser[userId] || [], [knowledgeBasesByUser, userId]);

  useEffect(() => {
    if (!knowledgeBases.some((item) => item.kbId === selectedKbId)) {
      setSelectedKbId("");
    }
  }, [knowledgeBases, selectedKbId]);

  const recentTasksQuery = useQuery({
    queryKey: ["workspace-recent-tasks"],
    queryFn: () => fetchRecentTasks(0, 10),
    refetchInterval: 12000
  });

  const activeTaskQuery = useQuery({
    queryKey: ["workspace-active-task", activeTaskId],
    queryFn: () => fetchTask(activeTaskId!),
    enabled: Boolean(activeTaskId),
    refetchInterval: usePollingFallback ? 5000 : false
  });

  useEffect(() => {
    const task = activeTaskQuery.data;
    if (!task) {
      return;
    }

    if (task.status === "PENDING") {
      setProgress((current) => Math.max(current, 8));
      return;
    }

    if (task.status === "RUNNING") {
      setProgress((current) => Math.max(current, 18));
      return;
    }

    if (task.status === "COMPLETED" || task.status === "FAILED") {
      setProgress(100);
      setUsePollingFallback(false);
      queryClient.invalidateQueries({ queryKey: ["workspace-recent-tasks"] });
    }
  }, [activeTaskQuery.data, queryClient]);

  useEffect(() => {
    if (!activeTaskId) {
      return;
    }

    setUsePollingFallback(false);

    return subscribeToTaskStream(activeTaskId, {
      onEvent: (type, payload) => {
        setTimeline((current) => {
          const next = [makeTimelineEntry(type, payload), ...current];
          return next.slice(0, 18);
        });
        setProgress(payload.percentage);

        if (type === "complete" || type === "error") {
          setUsePollingFallback(true);
          queryClient.invalidateQueries({ queryKey: ["workspace-active-task", activeTaskId] });
          queryClient.invalidateQueries({ queryKey: ["workspace-recent-tasks"] });
        }
      },
      onTransportError: () => {
        setUsePollingFallback(true);
      }
    });
  }, [activeTaskId, queryClient]);

  const createKbMutation = useMutation({
    mutationFn: ({ userId: currentUserId, name }: { userId: string; name: string }) =>
      createKnowledgeBase(currentUserId, name),
    onSuccess: (data) => {
      const entry: StoredKnowledgeBase = {
        kbId: data.kbId,
        name: kbName.trim() || "未命名知识库",
        userId,
        createdAt: new Date().toISOString()
      };
      addKnowledgeBase(entry);
      setSelectedKbId(data.kbId);
      setKbName("");
      setWorkspaceMessage(`知识库已创建：${entry.name}`);
    },
    onError: (error: Error) => {
      setWorkspaceMessage(error.message);
    }
  });

  const uploadMutation = useMutation({
    mutationFn: ({ kbId, file }: { kbId: string; file: File }) => uploadKnowledgeDocument(kbId, file),
    onSuccess: (response) => {
      setDocumentMessage(
        response.duplicate
          ? `检测到重复文档，已复用现有记录（docId: ${response.docId}）。`
          : `文档上传成功，切分 ${response.chunksCount} 个 chunk。`
      );
    },
    onError: (error: Error) => {
      setDocumentMessage(error.message);
    }
  });

  const createTaskMutation = useMutation({
    mutationFn: ({ currentTopic, kbId }: { currentTopic: string; kbId: string | null }) =>
      createResearchTask(currentTopic, kbId, userId),
    onSuccess: (response) => {
      setActiveTaskId(response.taskId);
      setProgress(8);
      setTimeline([
        makeTimelineEntry("progress", {
          message: "研究任务已提交，正在建立流式连接。",
          percentage: 8,
          timestamp: new Date().toISOString()
        })
      ]);
      setWorkspaceMessage(selectedKbId ? "当前任务已进入知识库增强研究模式。" : "当前任务将直接进入联网研究模式。");
      queryClient.invalidateQueries({ queryKey: ["workspace-recent-tasks"] });
      queryClient.invalidateQueries({ queryKey: ["workspace-active-task", response.taskId] });
    },
    onError: (error: Error) => {
      setWorkspaceMessage(error.message);
    }
  });

  const selectedTask: ResearchTaskResponse | null =
    activeTaskQuery.data ||
    recentTasksQuery.data?.content.find((item) => item.taskId === activeTaskId) ||
    recentTasksQuery.data?.content[0] ||
    null;

  const displayProgress =
    selectedTask && selectedTask.taskId === activeTaskId
      ? Math.max(progress, statusProgress(selectedTask.status))
      : statusProgress(selectedTask?.status ?? null);

  useEffect(() => {
    if (!selectedTask) {
      return;
    }

    setProgress(statusProgress(selectedTask.status));
    setTimeline([
      makeTimelineEntry(
        selectedTask.status === "FAILED"
          ? "error"
          : selectedTask.status === "COMPLETED"
            ? "complete"
            : "progress",
        summarizeTask(selectedTask)
      )
    ]);
  }, [selectedTask?.taskId]);

  const currentReport = sanitizeReport(selectedTask?.report ?? null);
  const reportSummary = extractSummary(selectedTask?.report ?? null);
  const reportOutline = buildReportOutline(selectedTask?.report ?? null);
  const sourceScope = selectedTask?.kbId ? ["公开网页", "上传文档", "知识库"] : ["公开网页"];

  const phaseItems = [
    {
      title: "确认研究目标",
      description: "根据主题建立研究方向与约束。",
      active: displayProgress >= 8
    },
    {
      title: "审批研究计划",
      description: "把任务拆成可执行的检索与分析步骤。",
      active: displayProgress >= 22
    },
    {
      title: "检索与补充来源",
      description: "优先本地上下文，再补充外部网页。",
      active: displayProgress >= 45
    },
    {
      title: "生成最终报告",
      description: "将发现、依据和建议整理为结构化 Markdown。",
      active: displayProgress >= 78
    }
  ];

  const handleCreateKnowledgeBase = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!userId) {
      return;
    }

    createKbMutation.mutate({
      userId,
      name: kbName
    });
  };

  const handleUploadDocument = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    if (!file || !selectedKbId) {
      return;
    }

    uploadMutation.mutate({
      kbId: selectedKbId,
      file
    });
    event.target.value = "";
  };

  const handleCreateTask = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!topic.trim()) {
      setWorkspaceMessage("请输入研究主题。");
      return;
    }

    createTaskMutation.mutate({
      currentTopic: topic.trim(),
      kbId: selectedKbId || null
    });
  };

  return (
    <main className={`app-page ${styles.page}`}>
      <DeepSpaceScene className={styles.sceneLayer} variant="workspace" />

      <header className={styles.topbar}>
        <div className={styles.topbarBrand}>
          <span className={styles.kicker}>Nexus DeepResearch</span>
          <h1 className={`font-display ${styles.topbarTitle}`}>研究工作台</h1>
        </div>

        <div className={styles.topbarCenter}>
          <span className={styles.sessionBadge}>{selectedTask?.topic || "等待新研究任务"}</span>
        </div>

        <div className={styles.topbarActions}>
          <span className={styles.topbarBadge}>{userId || "未初始化用户"}</span>
          <Link to="/" className={styles.topbarLink}>
            返回首页
          </Link>
        </div>
      </header>

      <section className={styles.workspaceShell}>
        <aside className={styles.controlSidebar}>
          <div className={`${styles.sidebarPanel} glass-panel`}>
            <div className={styles.sidebarSection}>
              <span className={styles.kicker}>用户</span>
              <label className={styles.fieldLabel} htmlFor="user-id-input">
                X-User-Id
              </label>
              <input
                id="user-id-input"
                className={styles.textInput}
                value={editableUserId}
                onChange={(event) => setEditableUserId(event.target.value)}
                onBlur={() => setUserId(editableUserId)}
              />
              <button className={styles.secondaryAction} type="button" onClick={() => setUserId(editableUserId)}>
                应用
              </button>
            </div>

            <form className={styles.sidebarSection} onSubmit={handleCreateKnowledgeBase}>
              <span className={styles.kicker}>知识库</span>
              <label className={styles.fieldLabel} htmlFor="kb-name">
                创建知识库
              </label>
              <input
                id="kb-name"
                className={styles.textInput}
                value={kbName}
                onChange={(event) => setKbName(event.target.value)}
                placeholder="例如：行业资料"
              />
              <button className={styles.secondaryAction} type="submit" disabled={createKbMutation.isPending}>
                {createKbMutation.isPending ? "创建中..." : "创建"}
              </button>
            </form>

            <div className={styles.sidebarSection}>
              <span className={styles.kicker}>来源范围</span>
              <label className={styles.fieldLabel} htmlFor="kb-select">
                选择知识库
              </label>
              <select
                id="kb-select"
                className={styles.textInput}
                value={selectedKbId}
                onChange={(event) => setSelectedKbId(event.target.value)}
              >
                <option value="">仅使用公开网页</option>
                {knowledgeBases.map((item) => (
                  <option key={item.kbId} value={item.kbId}>
                    {item.name}
                  </option>
                ))}
              </select>
              <p className={styles.mutedHint}>
                {knowledgeBases.length
                  ? `当前用户已保存 ${knowledgeBases.length} 个知识库，可随时切换为本地增强模式。`
                  : "当前还没有本地知识库，本次也可以直接发起联网研究。"}
              </p>

              <label className={styles.uploadField}>
                <input
                  type="file"
                  accept="application/pdf"
                  disabled={!selectedKbId || uploadMutation.isPending}
                  onChange={handleUploadDocument}
                />
                <span>{uploadMutation.isPending ? "上传中..." : "上传 PDF 到知识库"}</span>
              </label>
              {documentMessage ? <p className={styles.messageText}>{documentMessage}</p> : null}
            </div>

            <form className={styles.sidebarSection} onSubmit={handleCreateTask}>
              <span className={styles.kicker}>研究任务</span>
              <label className={styles.fieldLabel} htmlFor="topic">
                输入研究主题
              </label>
              <textarea
                id="topic"
                className={styles.textArea}
                rows={7}
                value={topic}
                onChange={(event) => setTopic(event.target.value)}
                placeholder="例如：总结 2026 年 AI Agent 平台的三个工程实践重点"
              />
              <p className={styles.mutedHint}>
                {selectedKbId ? "本次任务会先查知识库，再补充联网结果。" : "本次任务仅使用公开网页和已有上下文。"}
              </p>
              <button className={styles.primaryAction} type="submit" disabled={createTaskMutation.isPending}>
                {createTaskMutation.isPending ? "启动中..." : "开始 Deep Research"}
              </button>
              {workspaceMessage ? <p className={styles.messageText}>{workspaceMessage}</p> : null}
            </form>
          </div>
        </aside>

        <section className={styles.reportColumn}>
          <div className={`${styles.reportCanvas} glass-panel`}>
            <div className={styles.reportHeader}>
              <div>
                <span className={styles.kicker}>报告视图</span>
                <h2 className={`font-display ${styles.reportTitle}`}>{selectedTask?.topic || "等待研究任务开始"}</h2>
                <p className={styles.messageText}>
                  {selectedTask?.taskId
                    ? `任务编号 ${selectedTask.taskId}`
                    : "创建任务后，系统会先建立研究计划，再逐步写入最终报告。"}
                </p>
              </div>
              <div className={styles.reportMeta}>
                <span className={styles.statusPill} data-tone={statusTone(selectedTask?.status ?? null)}>
                  {statusLabel(selectedTask?.status ?? null)}
                </span>
                <span className={styles.topbarBadge}>{displayProgress}%</span>
              </div>
            </div>

            <div className={styles.progressBlock}>
              <div className={styles.progressHead}>
                <span className={styles.kicker}>研究进度</span>
                <span className={styles.progressText}>
                  {usePollingFallback ? "流式中断，已回退轮询" : "实时流正在推进"}
                </span>
              </div>
              <div className={styles.progressTrack}>
                <span className={styles.progressFill} style={{ width: `${displayProgress}%` }} />
              </div>
            </div>

            <div className={styles.reportBody}>
              {selectedTask?.status === "FAILED" ? (
                <div className={styles.alertBox}>
                  <span className={styles.kicker}>错误摘要</span>
                  <p>{reportSummary || "本次任务失败，但没有返回更详细的摘要。"}</p>
                </div>
              ) : null}

              {currentReport ? (
                <div className={styles.reportArticle}>
                  <ReactMarkdown>{currentReport}</ReactMarkdown>
                </div>
              ) : (
                <div className={styles.reportPlaceholder}>
                  <div className={styles.placeholderSection}>
                    <span className={styles.placeholderTitle}>研究计划</span>
                    <p>任务启动后，这里会优先出现结构化研究结果，后续再由最终报告覆盖和整理。</p>
                  </div>
                  <div className={styles.placeholderSection}>
                    <span className={styles.placeholderTitle}>执行方式</span>
                    <p>系统会先拆解问题，再结合知识库和公网来源逐步推进，活动流会同步显示每个阶段。</p>
                  </div>
                  <div className={styles.placeholderSection}>
                    <span className={styles.placeholderTitle}>最终交付</span>
                    <p>执行摘要、关键发现、数据支撑、建议和来源列表会在这里以 Markdown 形式沉淀，便于阅读和复核。</p>
                  </div>
                </div>
              )}
            </div>
          </div>
        </section>

        <aside className={styles.activitySidebar}>
          <div className={`${styles.sidebarPanel} glass-panel`}>
            <div className={styles.sidebarSection}>
              <div className={styles.sectionHeader}>
                <span className={styles.kicker}>研究计划</span>
                <span className={styles.sectionMeta}>{phaseItems.filter((item) => item.active).length}/4</span>
              </div>
              <div className={styles.phaseList}>
                {phaseItems.map((item, index) => (
                  <article key={item.title} className={styles.phaseItem} data-active={item.active ? "true" : "false"}>
                    <span className={styles.phaseIndex}>{String(index + 1).padStart(2, "0")}</span>
                    <div>
                      <strong>{item.title}</strong>
                      <p>{item.description}</p>
                    </div>
                  </article>
                ))}
              </div>
            </div>

            <div className={styles.sidebarSection}>
              <div className={styles.sectionHeader}>
                <span className={styles.kicker}>来源控制</span>
                <span className={styles.sectionMeta}>{sourceScope.length} 类</span>
              </div>
              <div className={styles.scopeChips}>
                {sourceScope.map((item) => (
                  <span key={item} className={styles.scopeChip}>
                    {item}
                  </span>
                ))}
              </div>
            </div>

            <div className={styles.sidebarSection}>
              <div className={styles.sectionHeader}>
                <span className={styles.kicker}>活动流</span>
                <span className={styles.sectionMeta}>{timeline.length} 条</span>
              </div>
              <div className={styles.timelineList}>
                {timeline.length === 0 ? (
                  <div className={styles.emptyState}>等待任务启动后，这里会显示阶段进展与执行活动。</div>
                ) : (
                  timeline.map((entry) => (
                    <article key={entry.id} className={styles.timelineItem}>
                      <span className={styles.timelineType}>{streamLabel(entry.type)}</span>
                      <div>
                        <div className={styles.timelineMessage}>{entry.message}</div>
                        <div className={styles.timelineMeta}>
                          {entry.percentage}% · {new Date(entry.timestamp).toLocaleTimeString("zh-CN")}
                        </div>
                      </div>
                    </article>
                  ))
                )}
              </div>
            </div>

            <div className={styles.sidebarSection}>
              <div className={styles.sectionHeader}>
                <span className={styles.kicker}>报告目录</span>
                <span className={styles.sectionMeta}>{reportOutline.length}</span>
              </div>
              {reportOutline.length ? (
                <div className={styles.outlineList}>
                  {reportOutline.map((item) => (
                    <div key={item} className={styles.outlineItem}>
                      {item}
                    </div>
                  ))}
                </div>
              ) : (
                <div className={styles.emptyState}>报告生成后，这里会出现章节目录，便于快速导航。</div>
              )}
            </div>

            <div className={styles.sidebarSection}>
              <div className={styles.sectionHeader}>
                <span className={styles.kicker}>最近任务</span>
                <span className={styles.sectionMeta}>{recentTasksQuery.data?.content?.length ?? 0}</span>
              </div>
              <div className={styles.historyList}>
                {recentTasksQuery.data?.content?.length ? (
                  recentTasksQuery.data.content.map((task) => (
                    <button
                      key={task.taskId}
                      className={styles.historyItem}
                      type="button"
                      onClick={() => {
                        setActiveTaskId(task.taskId);
                        setWorkspaceMessage(`已切换到任务 ${task.taskId}`);
                      }}
                    >
                      <div className={styles.historyHeader}>
                        <span className={styles.statusPill} data-tone={statusTone(task.status)}>
                          {statusLabel(task.status)}
                        </span>
                        <span className={styles.historyDate}>{new Date(task.createdAt).toLocaleDateString("zh-CN")}</span>
                      </div>
                      <div className={styles.historyTopic}>{task.topic}</div>
                      <div className={styles.historyMeta}>
                        <span>{task.kbId ? "知识库增强" : "联网研究"}</span>
                        <span>{task.taskId}</span>
                      </div>
                    </button>
                  ))
                ) : (
                  <div className={styles.emptyState}>还没有任务记录，先从左侧发起一个研究任务。</div>
                )}
              </div>
            </div>
          </div>
        </aside>
      </section>
    </main>
  );
}
