import { useEffect, useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Link, useNavigate } from "react-router-dom";
import AppShell from "../components/AppShell";
import AuthPanel from "../components/AuthPanel";
import { createResearchTask, fetchKnowledgeBases, fetchTasks } from "../lib/api";
import { formatDateTime, reportSummary, taskPhaseLabel, taskStatusLabel, taskTone } from "../lib/format";
import { badgeClasses } from "../lib/presentation";
import { useAppStore } from "../store/appStore";
import type { ResearchTaskResponse } from "../lib/types";
import styles from "./Workbench.module.css";

const statusOptions = [
  { value: "", label: "全部状态" },
  { value: "PENDING", label: "待调度" },
  { value: "RUNNING", label: "执行中" },
  { value: "RETRIEVING", label: "检索中" },
  { value: "ANALYZING", label: "分析中" },
  { value: "GENERATING_REPORT", label: "生成报告" },
  { value: "COMPLETED", label: "已完成" },
  { value: "FAILED", label: "失败" },
  { value: "CANCELED", label: "已取消" },
  { value: "TIMEOUT", label: "超时" },
  { value: "RETRYING", label: "重试中" }
] as const;

function summarizeMetrics(tasks: ResearchTaskResponse[]) {
  return {
    total: tasks.length,
    running: tasks.filter((task) => ["RUNNING", "RETRIEVING", "ANALYZING", "GENERATING_REPORT", "RETRYING"].includes(task.status)).length,
    completed: tasks.filter((task) => task.status === "COMPLETED").length,
    failed: tasks.filter((task) => ["FAILED", "TIMEOUT"].includes(task.status)).length
  };
}

export default function TaskCenterPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const user = useAppStore((state) => state.user);
  const setActiveTaskId = useAppStore((state) => state.setActiveTaskId);
  const [topic, setTopic] = useState("");
  const [selectedKbId, setSelectedKbId] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [keyword, setKeyword] = useState("");
  const [message, setMessage] = useState<string | null>(null);

  const knowledgeBaseQuery = useQuery({
    queryKey: ["knowledge-bases"],
    queryFn: fetchKnowledgeBases,
    enabled: Boolean(user)
  });

  useEffect(() => {
    const firstKbId = knowledgeBaseQuery.data?.[0]?.kbId || "";
    if (!selectedKbId && firstKbId) {
      setSelectedKbId(firstKbId);
    }
  }, [knowledgeBaseQuery.data, selectedKbId]);

  const tasksQuery = useQuery({
    queryKey: ["tasks", statusFilter, keyword],
    queryFn: () => fetchTasks({ page: 0, size: 12, status: statusFilter || undefined, keyword: keyword || undefined }),
    enabled: Boolean(user),
    refetchInterval: 10000
  });

  const createTaskMutation = useMutation({
    mutationFn: () => createResearchTask(topic.trim(), selectedKbId || null),
    onSuccess: (response) => {
      setActiveTaskId(response.taskId);
      setMessage(null);
      void queryClient.invalidateQueries({ queryKey: ["tasks"] });
      navigate(`/tasks/${response.taskId}`);
    },
    onError: (error: Error) => {
      setMessage(error.message);
    }
  });

  const tasks = tasksQuery.data?.content ?? [];
  const metrics = useMemo(() => summarizeMetrics(tasks), [tasks]);

  if (!user) {
    return (
      <AppShell
        title="任务中心"
        subtitle="登录后创建研究任务、订阅 SSE 进度并回看历史执行结果。"
      >
        <div className={styles.gridTwo}>
          <AuthPanel onSuccess={() => void queryClient.invalidateQueries()} />
          <div className={styles.card}>
            <h2 className={`font-display ${styles.cardTitle}`}>进入后可直接使用的能力</h2>
            <p className={styles.cardText}>任务中心已经接入新的任务状态机、历史过滤、重试与取消操作，以及带引用的报告链路。</p>
            <div className={styles.list}>
              <div className={styles.itemCard}>
                <h3 className={`font-display ${styles.itemTitle}`}>实时阶段追踪</h3>
                <p className={styles.itemMeta}>展示 `RETRIEVING / ANALYZING / GENERATING_REPORT` 等细分阶段和事件时间线。</p>
              </div>
              <div className={styles.itemCard}>
                <h3 className={`font-display ${styles.itemTitle}`}>失败可恢复</h3>
                <p className={styles.itemMeta}>失败、超时和取消任务可直接重试，并保留重试次数与 traceId。</p>
              </div>
              <div className={styles.itemCard}>
                <h3 className={`font-display ${styles.itemTitle}`}>报告可追溯</h3>
                <p className={styles.itemMeta}>任务详情和报告页会直接展示引用快照与来源证据卡片。</p>
              </div>
            </div>
          </div>
        </div>
      </AppShell>
    );
  }

  return (
    <AppShell
      title="任务中心"
      subtitle="从这里发起研究任务，按状态筛选历史记录，并进入实时事件与报告详情。"
    >
      <div className={styles.metricGrid}>
        <div className={styles.metricCard}>
          <span className={styles.metricLabel}>当前页任务</span>
          <strong className={`font-display ${styles.metricValue}`}>{metrics.total}</strong>
        </div>
        <div className={styles.metricCard}>
          <span className={styles.metricLabel}>进行中</span>
          <strong className={`font-display ${styles.metricValue}`}>{metrics.running}</strong>
        </div>
        <div className={styles.metricCard}>
          <span className={styles.metricLabel}>已完成</span>
          <strong className={`font-display ${styles.metricValue}`}>{metrics.completed}</strong>
        </div>
        <div className={styles.metricCard}>
          <span className={styles.metricLabel}>失败 / 超时</span>
          <strong className={`font-display ${styles.metricValue}`}>{metrics.failed}</strong>
        </div>
      </div>

      <div className={styles.gridTwo}>
        <section className={styles.card}>
          <div className={styles.headerRow}>
            <div>
              <h2 className={`font-display ${styles.cardTitle}`}>创建研究任务</h2>
              <p className={styles.cardText}>创建后立即进入后台异步执行，详情页会自动订阅 SSE 更新。</p>
            </div>
            <Link to="/knowledge-bases" className={styles.secondaryButton}>
              管理知识库
            </Link>
          </div>

          <form
            className={styles.form}
            onSubmit={(event) => {
              event.preventDefault();
              createTaskMutation.mutate();
            }}
          >
            <label className={styles.field}>
              <span className={styles.label}>研究主题</span>
              <textarea
                className={styles.textarea}
                value={topic}
                onChange={(event) => setTopic(event.target.value)}
                placeholder="例如：2026 年中国企业私有化部署 AI 研究助理的主要采购驱动因素"
              />
            </label>

            <label className={styles.field}>
              <span className={styles.label}>知识库范围</span>
              <select className={styles.select} value={selectedKbId} onChange={(event) => setSelectedKbId(event.target.value)}>
                <option value="">不使用知识库</option>
                {(knowledgeBaseQuery.data ?? []).map((knowledgeBase) => (
                  <option key={knowledgeBase.kbId} value={knowledgeBase.kbId}>
                    {knowledgeBase.name}
                  </option>
                ))}
              </select>
            </label>

            {message ? <p className={styles.errorText}>{message}</p> : null}

            <div className={styles.actions}>
              <button type="submit" className={styles.primaryButton} disabled={createTaskMutation.isPending || !topic.trim()}>
                {createTaskMutation.isPending ? "提交中..." : "创建并进入详情"}
              </button>
              <span className={styles.note}>当前登录用户：{user.displayName}</span>
            </div>
          </form>
        </section>

        <section className={styles.card}>
          <div className={styles.headerRow}>
            <div>
              <h2 className={`font-display ${styles.cardTitle}`}>历史任务</h2>
              <p className={styles.cardText}>支持按状态和关键字过滤，并可进入任务详情页继续观察。</p>
            </div>
          </div>

          <div className={styles.toolbar}>
            <input
              className={styles.input}
              value={keyword}
              onChange={(event) => setKeyword(event.target.value)}
              placeholder="按主题搜索"
            />
            <select className={styles.select} value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)}>
              {statusOptions.map((option) => (
                <option key={option.value} value={option.value}>
                  {option.label}
                </option>
              ))}
            </select>
          </div>

          {tasksQuery.isLoading ? <p className={styles.muted}>正在加载任务列表...</p> : null}
          {tasksQuery.error instanceof Error ? <p className={styles.errorText}>{tasksQuery.error.message}</p> : null}

          <div className={styles.list}>
            {tasks.map((task) => (
              <Link key={task.taskId} to={`/tasks/${task.taskId}`} className={styles.taskLink}>
                <div className={styles.itemHeader}>
                  <strong>{task.topic}</strong>
                  <span className={badgeClasses(styles, taskTone(task.status))}>{taskStatusLabel(task.status)}</span>
                </div>
                <div className={styles.metaRow}>
                  <span className={styles.note}>阶段：{taskPhaseLabel(task.phase)}</span>
                  <span className={styles.note}>更新时间：{formatDateTime(task.updatedAt)}</span>
                  <span className={styles.note}>重试：{task.retryCount}</span>
                </div>
                <div className={styles.progressTrack}>
                  <span className={styles.progressValue} style={{ width: `${task.progress}%` }} />
                </div>
                <p className={styles.itemMeta}>{reportSummary(task) || task.errorMessage || "任务已创建，等待更多阶段输出。"}</p>
              </Link>
            ))}
          </div>

          {!tasks.length && !tasksQuery.isLoading ? <div className={styles.emptyState}>当前过滤条件下没有任务。</div> : null}
        </section>
      </div>
    </AppShell>
  );
}
