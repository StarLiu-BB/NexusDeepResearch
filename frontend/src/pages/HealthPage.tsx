import { useQuery } from "@tanstack/react-query";
import AppShell from "../components/AppShell";
import AuthPanel from "../components/AuthPanel";
import { fetchAdminHealth, fetchJavaHealth, fetchPythonHealth } from "../lib/api";
import { badgeClasses } from "../lib/presentation";
import { useAppStore } from "../store/appStore";
import styles from "./Workbench.module.css";

function healthTone(status?: string) {
  return status === "ok" || status === "connected" || status === "configured" || status === "ready" ? "success" : status === "degraded" ? "warning" : "danger";
}

export default function HealthPage() {
  const user = useAppStore((state) => state.user);
  const isAdmin = user?.role === "ADMIN";

  const javaHealthQuery = useQuery({
    queryKey: ["java-health"],
    queryFn: fetchJavaHealth,
    refetchInterval: 30000
  });

  const pythonHealthQuery = useQuery({
    queryKey: ["python-health"],
    queryFn: fetchPythonHealth,
    refetchInterval: 15000
  });

  const adminHealthQuery = useQuery({
    queryKey: ["admin-health"],
    queryFn: fetchAdminHealth,
    enabled: isAdmin,
    refetchInterval: 15000
  });

  return (
    <AppShell
      title="系统健康页"
      subtitle="聚合 Java、Python 和基础设施探针结果，辅助发布前回归检查。"
    >
      <div className={styles.healthGrid}>
        <article className={styles.healthItem}>
          <div className={styles.itemHeader}>
            <strong>Java 主服务</strong>
            <span className={badgeClasses(styles, healthTone(javaHealthQuery.data?.status))}>{javaHealthQuery.data?.status ?? "unknown"}</span>
          </div>
          <p className={styles.itemMeta}>LLM: {javaHealthQuery.data?.llm ?? "-"}</p>
          <p className={styles.itemMeta}>Model: {javaHealthQuery.data?.model ?? "-"}</p>
        </article>

        <article className={styles.healthItem}>
          <div className={styles.itemHeader}>
            <strong>Python RAG 服务</strong>
            <span className={badgeClasses(styles, healthTone(pythonHealthQuery.data?.status))}>{pythonHealthQuery.data?.status ?? "unknown"}</span>
          </div>
          <p className={styles.itemMeta}>Embedding: {pythonHealthQuery.data?.model ?? "-"}</p>
          <p className={styles.itemMeta}>Milvus: {pythonHealthQuery.data?.milvus ?? "-"}</p>
          <p className={styles.itemMeta}>Reranker: {pythonHealthQuery.data?.reranker ?? "-"}</p>
        </article>
      </div>

      {isAdmin ? (
        <section className={styles.card}>
          <div className={styles.headerRow}>
            <div>
              <h2 className={`font-display ${styles.cardTitle}`}>管理员基础设施探针</h2>
              <p className={styles.cardText}>需要 ADMIN 会话，聚合 MySQL、Redis、Milvus 和 SSE 活跃连接数。</p>
            </div>
            {adminHealthQuery.data ? <span className={badgeClasses(styles, healthTone(adminHealthQuery.data.status))}>{adminHealthQuery.data.status}</span> : null}
          </div>

          {adminHealthQuery.error instanceof Error ? <p className={styles.errorText}>{adminHealthQuery.error.message}</p> : null}

          <div className={styles.metricGrid}>
            <div className={styles.metricCard}>
              <span className={styles.metricLabel}>Java</span>
              <strong className={`font-display ${styles.metricValue}`}>{adminHealthQuery.data?.javaService ?? "-"}</strong>
            </div>
            <div className={styles.metricCard}>
              <span className={styles.metricLabel}>Python</span>
              <strong className={`font-display ${styles.metricValue}`}>{adminHealthQuery.data?.pythonService ?? "-"}</strong>
            </div>
            <div className={styles.metricCard}>
              <span className={styles.metricLabel}>MySQL / Redis</span>
              <strong className={`font-display ${styles.metricValue}`}>{`${adminHealthQuery.data?.mysql ?? "-"} / ${adminHealthQuery.data?.redis ?? "-"}`}</strong>
            </div>
            <div className={styles.metricCard}>
              <span className={styles.metricLabel}>Milvus / SSE</span>
              <strong className={`font-display ${styles.metricValue}`}>{`${adminHealthQuery.data?.milvus ?? "-"} / ${adminHealthQuery.data?.activeEmitters ?? 0}`}</strong>
            </div>
          </div>
        </section>
      ) : (
        <div className={styles.gridTwo}>
          <section className={styles.card}>
            <h2 className={`font-display ${styles.cardTitle}`}>管理员视角未开启</h2>
            <p className={styles.cardText}>当前账号不是 `ADMIN`，因此不会请求 `/api/v1/admin/health`。如需查看 MySQL、Redis、Milvus 和队列积压指标，请以管理员身份登录。</p>
          </section>
          {!user ? <AuthPanel description="如果你有管理员账号，可以直接在这里登录后刷新页面。" /> : <section className={styles.card}><p className={styles.cardText}>当前账号角色：{user.role}</p></section>}
        </div>
      )}
    </AppShell>
  );
}
