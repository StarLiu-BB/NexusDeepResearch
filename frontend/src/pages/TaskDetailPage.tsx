import { useEffect, useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import ReactMarkdown from "react-markdown";
import { Link, useParams } from "react-router-dom";
import AppShell from "../components/AppShell";
import AuthPanel from "../components/AuthPanel";
import { cancelTask, fetchTask, fetchTaskCitations, fetchTaskEvents, retryTask } from "../lib/api";
import { citationTitle, compactText, formatFullDateTime, taskPhaseLabel, taskStatusLabel, taskTone } from "../lib/format";
import { badgeClasses } from "../lib/presentation";
import { subscribeToTaskStream } from "../lib/sse";
import { useAppStore } from "../store/appStore";
import type { TaskEventResponse } from "../lib/types";
import styles from "./Workbench.module.css";

function eventKey(event: TaskEventResponse) {
  return event.eventId ? String(event.eventId) : `${event.timestamp}-${event.eventType}-${event.message}`;
}

function mergeEvents(current: TaskEventResponse[], incoming: TaskEventResponse[]) {
  const merged = new Map<string, TaskEventResponse>();
  [...current, ...incoming].forEach((event) => {
    merged.set(eventKey(event), event);
  });
  return [...merged.values()].sort((left, right) => new Date(right.timestamp).getTime() - new Date(left.timestamp).getTime());
}

function isTerminal(status?: string | null) {
  return status === "COMPLETED" || status === "FAILED" || status === "TIMEOUT" || status === "CANCELED";
}

export default function TaskDetailPage() {
  const { taskId = "" } = useParams();
  const queryClient = useQueryClient();
  const user = useAppStore((state) => state.user);
  const setActiveTaskId = useAppStore((state) => state.setActiveTaskId);
  const [timeline, setTimeline] = useState<TaskEventResponse[]>([]);
  const [usePollingFallback, setUsePollingFallback] = useState(false);

  useEffect(() => {
    if (taskId) {
      setActiveTaskId(taskId);
    }
  }, [setActiveTaskId, taskId]);

  const taskQuery = useQuery({
    queryKey: ["task", taskId],
    queryFn: () => fetchTask(taskId),
    enabled: Boolean(user && taskId),
    refetchInterval: usePollingFallback ? 4000 : false
  });

  const eventsQuery = useQuery({
    queryKey: ["task-events", taskId],
    queryFn: () => fetchTaskEvents(taskId),
    enabled: Boolean(user && taskId)
  });

  const citationsQuery = useQuery({
    queryKey: ["task-citations", taskId],
    queryFn: () => fetchTaskCitations(taskId),
    enabled: Boolean(user && taskId)
  });

  useEffect(() => {
    if (eventsQuery.data) {
      setTimeline((current) => mergeEvents(current, eventsQuery.data));
    }
  }, [eventsQuery.data]);

  useEffect(() => {
    if (!user || !taskId) {
      return undefined;
    }

    setUsePollingFallback(false);

    return subscribeToTaskStream(taskId, {
      onEvent: (eventName, payload) => {
        setTimeline((current) => mergeEvents(current, [payload]));
        if (eventName === "completed" || eventName === "error") {
          setUsePollingFallback(true);
          void queryClient.invalidateQueries({ queryKey: ["task", taskId] });
          void queryClient.invalidateQueries({ queryKey: ["task-citations", taskId] });
        }
      },
      onTransportError: () => {
        setUsePollingFallback(true);
      }
    });
  }, [queryClient, taskId, user]);

  const cancelMutation = useMutation({
    mutationFn: () => cancelTask(taskId),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["task", taskId] });
      await queryClient.invalidateQueries({ queryKey: ["task-events", taskId] });
    }
  });

  const retryMutation = useMutation({
    mutationFn: () => retryTask(taskId),
    onSuccess: async () => {
      setUsePollingFallback(false);
      await queryClient.invalidateQueries({ queryKey: ["task", taskId] });
      await queryClient.invalidateQueries({ queryKey: ["task-events", taskId] });
    }
  });

  const task = taskQuery.data;
  const citations = citationsQuery.data ?? [];
  const canCancel = Boolean(task && !isTerminal(task.status) && !task.cancelRequested);
  const canRetry = Boolean(task && ["FAILED", "TIMEOUT", "CANCELED"].includes(task.status));
  const progress = task?.progress ?? timeline[0]?.progress ?? 0;

  if (!user) {
    return (
      <AppShell
        title="任务详情"
        subtitle="任务详情页会展示阶段、SSE 事件时间线、失败原因和引用概览。"
      >
        <AuthPanel description="登录后可查看任务详情、取消或重试任务，并打开完整报告。" />
      </AppShell>
    );
  }

  return (
    <AppShell
      title="任务详情"
      subtitle="这里会同步展示任务状态机、SSE 事件、错误分类和引用概览。"
      actions={task?.reportId ? <Link to={`/tasks/${task.taskId}/report`} className={styles.primaryButton}>查看完整报告</Link> : null}
    >
      {task ? (
        <div className={styles.metricGrid}>
          <div className={styles.metricCard}>
            <span className={styles.metricLabel}>当前状态</span>
            <strong className={`font-display ${styles.metricValue}`}>{taskStatusLabel(task.status)}</strong>
          </div>
          <div className={styles.metricCard}>
            <span className={styles.metricLabel}>当前阶段</span>
            <strong className={`font-display ${styles.metricValue}`}>{taskPhaseLabel(task.phase)}</strong>
          </div>
          <div className={styles.metricCard}>
            <span className={styles.metricLabel}>进度</span>
            <strong className={`font-display ${styles.metricValue}`}>{progress}%</strong>
          </div>
          <div className={styles.metricCard}>
            <span className={styles.metricLabel}>引用数</span>
            <strong className={`font-display ${styles.metricValue}`}>{citations.length}</strong>
          </div>
        </div>
      ) : null}

      <div className={styles.gridTwo}>
        <section className={styles.card}>
          <div className={styles.headerRow}>
            <div>
              <h2 className={`font-display ${styles.cardTitle}`}>{task?.topic || "任务加载中"}</h2>
              <p className={styles.cardText}>traceId: {task?.traceId || "-"}</p>
            </div>
            {task ? <span className={badgeClasses(styles, taskTone(task.status))}>{taskStatusLabel(task.status)}</span> : null}
          </div>

          <div className={styles.progressTrack}>
            <span className={styles.progressValue} style={{ width: `${progress}%` }} />
          </div>

          <div className={styles.metaRow}>
            <span className={styles.note}>创建时间：{formatFullDateTime(task?.createdAt)}</span>
            <span className={styles.note}>开始时间：{formatFullDateTime(task?.startedAt)}</span>
            <span className={styles.note}>完成时间：{formatFullDateTime(task?.completedAt)}</span>
            <span className={styles.note}>重试次数：{task?.retryCount ?? 0}</span>
          </div>

          {task?.errorMessage ? <p className={styles.errorText}>{task.errorCode || "TASK_ERROR"}: {task.errorMessage}</p> : null}

          <div className={styles.actions}>
            {canCancel ? (
              <button type="button" className={styles.dangerButton} disabled={cancelMutation.isPending} onClick={() => cancelMutation.mutate()}>
                {cancelMutation.isPending ? "取消中..." : "取消任务"}
              </button>
            ) : null}
            {canRetry ? (
              <button type="button" className={styles.secondaryButton} disabled={retryMutation.isPending} onClick={() => retryMutation.mutate()}>
                {retryMutation.isPending ? "重试中..." : "重试任务"}
              </button>
            ) : null}
            {task?.reportId ? (
              <Link to={`/tasks/${task.taskId}/report`} className={styles.primaryButton}>
                打开报告阅读页
              </Link>
            ) : null}
          </div>

          <section className={styles.reportCard}>
            <div className={styles.headerRow}>
              <h3 className={`font-display ${styles.reportTitle}`}>报告预览</h3>
              <span className={styles.note}>{task?.reportId ? `reportId: ${task.reportId}` : "报告尚未生成"}</span>
            </div>
            {task?.report ? (
              <div className={styles.reportBody}>
                <ReactMarkdown>{task.report}</ReactMarkdown>
              </div>
            ) : (
              <div className={styles.emptyState}>报告还未生成，等待 `GENERATING_REPORT` 阶段完成。</div>
            )}
          </section>
        </section>

        <section className={styles.card}>
          <div className={styles.headerRow}>
            <div>
              <h2 className={`font-display ${styles.cardTitle}`}>事件时间线</h2>
              <p className={styles.cardText}>SSE 中断后会自动回退到轮询，事件会持续写入这里。</p>
            </div>
            <span className={badgeClasses(styles, usePollingFallback ? "warning" : "active")}>
              {usePollingFallback ? "轮询回退" : "SSE 已连接"}
            </span>
          </div>

          {eventsQuery.error instanceof Error ? <p className={styles.errorText}>{eventsQuery.error.message}</p> : null}
          {taskQuery.error instanceof Error ? <p className={styles.errorText}>{taskQuery.error.message}</p> : null}

          <div className={styles.timeline}>
            {timeline.map((event) => (
              <article key={eventKey(event)} className={styles.timelineItem}>
                <div className={styles.itemHeader}>
                  <span className={badgeClasses(styles, taskTone(event.status))}>{taskStatusLabel(event.status)}</span>
                  <span className={styles.note}>{formatFullDateTime(event.timestamp)}</span>
                </div>
                <strong>{event.message}</strong>
                <div className={styles.metaRow}>
                  <span className={styles.note}>phase: {taskPhaseLabel(event.phase)}</span>
                  <span className={styles.note}>progress: {event.progress}%</span>
                  <span className={styles.note}>event: {event.eventType}</span>
                </div>
              </article>
            ))}
          </div>

          {!timeline.length && !eventsQuery.isLoading ? <div className={styles.emptyState}>任务还没有可展示的事件。</div> : null}

          <section className={styles.reportCard}>
            <div className={styles.headerRow}>
              <h3 className={`font-display ${styles.reportTitle}`}>引用概览</h3>
              <span className={styles.note}>{citations.length} 条</span>
            </div>
            <div className={styles.citationGrid}>
              {citations.slice(0, 6).map((citation) => (
                <article key={citation.citationId} className={styles.citationCard}>
                  <div className={styles.itemHeader}>
                    <strong>{citationTitle(citation)}</strong>
                    <span className={styles.note}>{citation.confidence?.toFixed(2) ?? "-"}</span>
                  </div>
                  <p className={styles.itemMeta}>{compactText(citation.claimText, 90)}</p>
                  <p className={styles.note}>{compactText(citation.snippet ?? "", 120)}</p>
                </article>
              ))}
            </div>
            {!citations.length ? <div className={styles.emptyState}>当前任务尚未沉淀引用。</div> : null}
          </section>
        </section>
      </div>
    </AppShell>
  );
}
