import { useMutation, useQuery } from "@tanstack/react-query";
import ReactMarkdown from "react-markdown";
import { useParams } from "react-router-dom";
import AppShell from "../components/AppShell";
import AuthPanel from "../components/AuthPanel";
import { downloadReport, fetchTask, fetchTaskCitations } from "../lib/api";
import { citationTitle, compactText, formatFullDateTime } from "../lib/format";
import { useAppStore } from "../store/appStore";
import styles from "./Workbench.module.css";

function triggerDownload(blob: Blob, fileName: string) {
  const objectUrl = URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = objectUrl;
  anchor.download = fileName;
  anchor.click();
  URL.revokeObjectURL(objectUrl);
}

export default function ReportPage() {
  const { taskId = "" } = useParams();
  const user = useAppStore((state) => state.user);

  const taskQuery = useQuery({
    queryKey: ["task", taskId],
    queryFn: () => fetchTask(taskId),
    enabled: Boolean(user && taskId)
  });

  const citationsQuery = useQuery({
    queryKey: ["task-citations", taskId],
    queryFn: () => fetchTaskCitations(taskId),
    enabled: Boolean(user && taskId)
  });

  const exportMutation = useMutation({
    mutationFn: async (format: "markdown" | "pdf") => {
      const reportId = taskQuery.data?.reportId;
      if (!reportId) {
        throw new Error("报告尚未生成，无法导出");
      }
      return downloadReport(reportId, format);
    },
    onSuccess: ({ blob, fileName }) => {
      triggerDownload(blob, fileName);
    }
  });

  if (!user) {
    return (
      <AppShell
        title="报告阅读页"
        subtitle="报告页会按段落展示研究内容，并在下方保留引用快照与导出能力。"
      >
        <AuthPanel description="登录后可以查看结构化报告、引用列表，并导出 Markdown / PDF。" />
      </AppShell>
    );
  }

  const task = taskQuery.data;
  const citations = citationsQuery.data ?? [];

  return (
    <AppShell
      title="报告阅读页"
      subtitle="报告先以结构化模型落库，再在这里输出 Markdown 阅读视图和导出操作。"
      actions={
        task?.reportId ? (
          <div className={styles.inlineActions}>
            <button type="button" className={styles.secondaryButton} disabled={exportMutation.isPending} onClick={() => exportMutation.mutate("markdown")}>
              导出 Markdown
            </button>
            <button type="button" className={styles.primaryButton} disabled={exportMutation.isPending} onClick={() => exportMutation.mutate("pdf")}>
              导出 PDF
            </button>
          </div>
        ) : null
      }
    >
      <div className={styles.gridTwo}>
        <section className={styles.card}>
          <div className={styles.headerRow}>
            <div>
              <h2 className={`font-display ${styles.cardTitle}`}>{task?.topic || "报告加载中"}</h2>
              <p className={styles.cardText}>任务完成时间：{formatFullDateTime(task?.completedAt)}</p>
            </div>
          </div>

          {taskQuery.error instanceof Error ? <p className={styles.errorText}>{taskQuery.error.message}</p> : null}
          {exportMutation.error instanceof Error ? <p className={styles.errorText}>{exportMutation.error.message}</p> : null}

          {task?.report ? (
            <article className={styles.reportBody}>
              <ReactMarkdown>{task.report}</ReactMarkdown>
            </article>
          ) : (
            <div className={styles.emptyState}>当前任务还没有可读取的报告内容。</div>
          )}
        </section>

        <section className={styles.card}>
          <div className={styles.headerRow}>
            <div>
              <h2 className={`font-display ${styles.cardTitle}`}>引用卡片</h2>
              <p className={styles.cardText}>历史报告保留静态引用快照，不依赖知识库文档当前是否仍存在。</p>
            </div>
            <span className={styles.note}>{citations.length} 条来源</span>
          </div>

          <div className={styles.citationGrid}>
            {citations.map((citation) => (
              <article key={citation.citationId} className={styles.citationCard}>
                <div className={styles.itemHeader}>
                  <strong>{citationTitle(citation)}</strong>
                  <span className={styles.note}>{citation.pageNumber ? `P.${citation.pageNumber}` : citation.sourceType}</span>
                </div>
                <p className={styles.itemMeta}>{compactText(citation.claimText, 120)}</p>
                <p className={styles.note}>{compactText(citation.snippet ?? "", 180)}</p>
                {citation.sourceUrl ? <a href={citation.sourceUrl} target="_blank" rel="noreferrer" className={styles.secondaryButton}>打开来源</a> : null}
              </article>
            ))}
          </div>

          {!citations.length && !citationsQuery.isLoading ? <div className={styles.emptyState}>暂无引用卡片。</div> : null}
        </section>
      </div>
    </AppShell>
  );
}
