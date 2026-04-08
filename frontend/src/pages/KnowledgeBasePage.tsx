import { useEffect, useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import AppShell from "../components/AppShell";
import AuthPanel from "../components/AuthPanel";
import {
  createKnowledgeBase,
  deleteKnowledgeDocument,
  fetchKnowledgeBases,
  fetchKnowledgeDocuments,
  rebuildKnowledgeBase,
  retryKnowledgeDocument,
  uploadKnowledgeDocument
} from "../lib/api";
import { documentStatusLabel, documentTone, formatDateTime, formatFileSize } from "../lib/format";
import { badgeClasses } from "../lib/presentation";
import { useAppStore } from "../store/appStore";
import styles from "./Workbench.module.css";

export default function KnowledgeBasePage() {
  const queryClient = useQueryClient();
  const user = useAppStore((state) => state.user);
  const [selectedKbId, setSelectedKbId] = useState("");
  const [kbName, setKbName] = useState("");
  const [message, setMessage] = useState<string | null>(null);

  const knowledgeBaseQuery = useQuery({
    queryKey: ["knowledge-bases"],
    queryFn: fetchKnowledgeBases,
    enabled: Boolean(user)
  });

  useEffect(() => {
    const knowledgeBases = knowledgeBaseQuery.data ?? [];
    if (!selectedKbId && knowledgeBases.length > 0) {
      setSelectedKbId(knowledgeBases[0].kbId);
      return;
    }
    if (selectedKbId && !knowledgeBases.some((knowledgeBase) => knowledgeBase.kbId === selectedKbId)) {
      setSelectedKbId(knowledgeBases[0]?.kbId ?? "");
    }
  }, [knowledgeBaseQuery.data, selectedKbId]);

  const documentsQuery = useQuery({
    queryKey: ["knowledge-documents", selectedKbId],
    queryFn: () => fetchKnowledgeDocuments(selectedKbId),
    enabled: Boolean(user && selectedKbId),
    refetchInterval: 8000
  });

  const createKbMutation = useMutation({
    mutationFn: () => createKnowledgeBase(kbName.trim()),
    onSuccess: async (response) => {
      setMessage(`知识库已创建：${response.name}`);
      setKbName("");
      setSelectedKbId(response.kbId);
      await queryClient.invalidateQueries({ queryKey: ["knowledge-bases"] });
    },
    onError: (error: Error) => {
      setMessage(error.message);
    }
  });

  const uploadMutation = useMutation({
    mutationFn: (file: File) => uploadKnowledgeDocument(selectedKbId, file),
    onSuccess: async (response) => {
      setMessage(response.message);
      await queryClient.invalidateQueries({ queryKey: ["knowledge-documents", selectedKbId] });
    },
    onError: (error: Error) => {
      setMessage(error.message);
    }
  });

  const retryMutation = useMutation({
    mutationFn: (docId: string) => retryKnowledgeDocument(selectedKbId, docId),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["knowledge-documents", selectedKbId] });
    }
  });

  const deleteMutation = useMutation({
    mutationFn: (docId: string) => deleteKnowledgeDocument(selectedKbId, docId),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["knowledge-documents", selectedKbId] });
    }
  });

  const rebuildMutation = useMutation({
    mutationFn: () => rebuildKnowledgeBase(selectedKbId),
    onSuccess: async (response) => {
      setMessage(`知识库重建已触发，重新排队文档数：${response.requeued}`);
      await queryClient.invalidateQueries({ queryKey: ["knowledge-documents", selectedKbId] });
    },
    onError: (error: Error) => {
      setMessage(error.message);
    }
  });

  const documents = documentsQuery.data ?? [];
  const readyCount = useMemo(() => documents.filter((document) => document.status === "READY").length, [documents]);

  if (!user) {
    return (
      <AppShell
        title="知识库管理"
        subtitle="上传文档会走后台异步处理，文档状态会在这里持续回写。"
      >
        <AuthPanel description="登录后才能创建知识库、上传文档并触发重建。" />
      </AppShell>
    );
  }

  return (
    <AppShell
      title="知识库管理"
      subtitle="文档上传后会按 `UPLOADED -> PROCESSING -> READY / FAILED` 推进，删除和重建都会同步更新索引状态。"
    >
      <div className={styles.metricGrid}>
        <div className={styles.metricCard}>
          <span className={styles.metricLabel}>知识库数量</span>
          <strong className={`font-display ${styles.metricValue}`}>{knowledgeBaseQuery.data?.length ?? 0}</strong>
        </div>
        <div className={styles.metricCard}>
          <span className={styles.metricLabel}>当前文档数</span>
          <strong className={`font-display ${styles.metricValue}`}>{documents.length}</strong>
        </div>
        <div className={styles.metricCard}>
          <span className={styles.metricLabel}>READY 文档</span>
          <strong className={`font-display ${styles.metricValue}`}>{readyCount}</strong>
        </div>
        <div className={styles.metricCard}>
          <span className={styles.metricLabel}>选中知识库</span>
          <strong className={`font-display ${styles.metricValue}`}>{selectedKbId ? 1 : 0}</strong>
        </div>
      </div>

      <div className={styles.gridSidebar}>
        <section className={styles.card}>
          <div className={styles.headerRow}>
            <div>
              <h2 className={`font-display ${styles.cardTitle}`}>知识库列表</h2>
              <p className={styles.cardText}>先创建知识库，再上传 PDF 或研究资料。</p>
            </div>
          </div>

          <form
            className={styles.form}
            onSubmit={(event) => {
              event.preventDefault();
              createKbMutation.mutate();
            }}
          >
            <label className={styles.field}>
              <span className={styles.label}>知识库名称</span>
              <input className={styles.input} value={kbName} onChange={(event) => setKbName(event.target.value)} />
            </label>
            <button type="submit" className={styles.primaryButton} disabled={createKbMutation.isPending || !kbName.trim()}>
              {createKbMutation.isPending ? "创建中..." : "创建知识库"}
            </button>
          </form>

          {message ? <p className={styles.successText}>{message}</p> : null}

          <div className={styles.kbList}>
            {(knowledgeBaseQuery.data ?? []).map((knowledgeBase) => (
              <button
                key={knowledgeBase.kbId}
                type="button"
                className={styles.kbItem}
                onClick={() => setSelectedKbId(knowledgeBase.kbId)}
              >
                <div className={styles.itemHeader}>
                  <strong>{knowledgeBase.name}</strong>
                  <span className={badgeClasses(styles, selectedKbId === knowledgeBase.kbId ? "active" : "muted")}>
                    {selectedKbId === knowledgeBase.kbId ? "当前" : "选择"}
                  </span>
                </div>
                <p className={styles.itemMeta}>创建于 {formatDateTime(knowledgeBase.createdAt)}</p>
              </button>
            ))}
          </div>
        </section>

        <section className={styles.card}>
          <div className={styles.headerRow}>
            <div>
              <h2 className={`font-display ${styles.cardTitle}`}>文档状态</h2>
              <p className={styles.cardText}>支持失败重试、删除和整库重建。</p>
            </div>
            <button
              type="button"
              className={styles.secondaryButton}
              disabled={!selectedKbId || rebuildMutation.isPending}
              onClick={() => rebuildMutation.mutate()}
            >
              {rebuildMutation.isPending ? "重建中..." : "重建索引"}
            </button>
          </div>

          <label className={styles.field}>
            <span className={styles.label}>上传文档</span>
            <input
              className={styles.input}
              type="file"
              accept=".pdf,.txt,.md"
              disabled={!selectedKbId || uploadMutation.isPending}
              onChange={(event) => {
                const file = event.target.files?.[0];
                if (file && selectedKbId) {
                  uploadMutation.mutate(file);
                  event.target.value = "";
                }
              }}
            />
          </label>

          {documentsQuery.error instanceof Error ? <p className={styles.errorText}>{documentsQuery.error.message}</p> : null}

          <div className={styles.documentList}>
            {documents.map((document) => (
              <article key={document.docId} className={styles.documentItem}>
                <div className={styles.itemHeader}>
                  <strong>{document.filename}</strong>
                  <span className={badgeClasses(styles, documentTone(document.status))}>{documentStatusLabel(document.status)}</span>
                </div>
                <div className={styles.metaRow}>
                  <span className={styles.note}>块数：{document.chunksCount}</span>
                  <span className={styles.note}>页数：{document.pageCount ?? "-"}</span>
                  <span className={styles.note}>体积：{formatFileSize(document.fileSize)}</span>
                  <span className={styles.note}>更新时间：{formatDateTime(document.updatedAt)}</span>
                </div>
                {document.errorMessage ? <p className={styles.errorText}>{document.errorMessage}</p> : null}
                <div className={styles.inlineActions}>
                  {document.status === "FAILED" ? (
                    <button
                      type="button"
                      className={styles.secondaryButton}
                      disabled={retryMutation.isPending}
                      onClick={() => retryMutation.mutate(document.docId)}
                    >
                      重试处理
                    </button>
                  ) : null}
                  {document.status !== "DELETED" ? (
                    <button
                      type="button"
                      className={styles.dangerButton}
                      disabled={deleteMutation.isPending}
                      onClick={() => deleteMutation.mutate(document.docId)}
                    >
                      删除文档
                    </button>
                  ) : null}
                </div>
              </article>
            ))}
          </div>

          {!documents.length && !documentsQuery.isLoading ? <div className={styles.emptyState}>当前知识库还没有文档。</div> : null}
        </section>
      </div>
    </AppShell>
  );
}
