import { motion } from "framer-motion";
import { useQuery } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import DeepSpaceScene from "../components/space/DeepSpaceScene";
import { fetchJavaHealth, fetchPythonHealth, fetchTasks } from "../lib/api";
import { useAppStore } from "../store/appStore";
import styles from "./LandingPage.module.css";

function serviceStatus(status?: string) {
  return status === "ok" ? "在线" : "波动中";
}

export default function LandingPage() {
  const user = useAppStore((state) => state.user);

  const javaHealthQuery = useQuery({
    queryKey: ["landing-java-health"],
    queryFn: fetchJavaHealth,
    refetchInterval: 60000
  });

  const pythonHealthQuery = useQuery({
    queryKey: ["landing-python-health"],
    queryFn: fetchPythonHealth,
    refetchInterval: 30000
  });

  const tasksQuery = useQuery({
    queryKey: ["landing-task-count", user?.userId],
    queryFn: () => fetchTasks({ page: 0, size: 6 }),
    enabled: Boolean(user),
    refetchInterval: 20000
  });

  const workflowHighlights = [
    {
      title: "任务状态可追踪",
      description: "从 PENDING 到 GENERATING_REPORT 的阶段流转会落库、推送 SSE，并在前端持续可见。"
    },
    {
      title: "证据和引用一体化",
      description: "报告阅读页直接绑定引用卡片、来源片段、页码与 URL，方便复核和继续深挖。"
    },
    {
      title: "知识库治理可运营",
      description: "文档上传、失败重试、删除和重建都在同一工作台完成，不再只停留在单次演示流程。"
    }
  ];

  const pipeline = [
    "创建知识库并异步处理文档",
    "创建研究任务并进入后台队列",
    "HyDE + Hybrid Search + RRF + Rerank",
    "多 Agent 分析并生成结构化报告",
    "在报告页查看引用并导出 Markdown / PDF"
  ];

  const signalRows = [
    {
      label: "Java 主服务",
      status: serviceStatus(javaHealthQuery.data?.status),
      detail: javaHealthQuery.data?.llm ? `LLM: ${javaHealthQuery.data.llm}` : "等待健康信号"
    },
    {
      label: "Python 微服务",
      status: serviceStatus(pythonHealthQuery.data?.status),
      detail: pythonHealthQuery.data?.model || "等待模型状态"
    },
    {
      label: "当前用户任务",
      status: user ? `${tasksQuery.data?.totalElements ?? 0} 个` : "登录后可见",
      detail: user ? "近期研究活动" : "任务中心需要 JWT 登录"
    }
  ];

  return (
    <main className={`app-page ${styles.page}`}>
      <DeepSpaceScene className={styles.sceneLayer} variant="landing" />

      <header className={styles.topbar}>
        <div className={styles.brandBlock}>
          <span className={styles.brandMark}>Nexus DeepResearch</span>
        </div>
        <div className={styles.topbarActions}>
          <Link to="/tasks" className={styles.topbarLink}>
            任务中心
          </Link>
          <Link to="/knowledge-bases" className={styles.topbarLink}>
            知识库
          </Link>
          <Link to="/health" className={styles.topbarLink}>
            系统健康
          </Link>
          <Link to="/tasks" className={styles.topbarButton}>
            {user ? "继续工作台" : "进入工作台"}
          </Link>
        </div>
      </header>

      <section className={styles.hero}>
        <div className={styles.heroGrid}>
          <motion.div
            className={styles.heroCopy}
            initial={{ opacity: 0, y: 24 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.72, ease: "easeOut" }}
          >
            <span className={styles.kicker}>Research Platform V1</span>
            <h1 className={`font-display ${styles.heroTitle}`}>
              把深度研究
              <br />
              做成可上线的
              <br />
              交付系统
            </h1>
            <p className={styles.heroDescription}>
              Nexus DeepResearch 不再只展示单次对话式研究结果，而是把任务编排、知识库治理、引用、报告导出和系统健康整合成一套完整工作台。
            </p>

            <div className={styles.heroActions}>
              <Link to="/tasks" className={styles.primaryButton}>
                打开任务中心
              </Link>
              <Link to="/knowledge-bases" className={styles.inlineLink}>
                先准备知识库
              </Link>
            </div>

            <div className={styles.heroNotes}>
              <span>JWT 登录</span>
              <span>实时 SSE</span>
              <span>引用导出</span>
            </div>
          </motion.div>

          <motion.div
            className={`${styles.heroProduct} glass-panel`}
            initial={{ opacity: 0, x: 24 }}
            animate={{ opacity: 1, x: 0 }}
            transition={{ duration: 0.72, ease: "easeOut", delay: 0.08 }}
          >
            <div className={styles.productChrome}>
              <span className={styles.chromeDot} />
              <span className={styles.chromeDot} />
              <span className={styles.chromeDot} />
              <span className={styles.chromeTitle}>Nexus V1 Workflow</span>
            </div>

            <div className={styles.productShell}>
              <aside className={styles.planPanel}>
                <div className={styles.panelLabelRow}>
                  <span className={styles.panelLabel}>任务链路</span>
                  <span className={styles.panelMeta}>5 Steps</span>
                </div>
                <div className={styles.planList}>
                  {pipeline.map((item, index) => (
                    <div key={item} className={styles.planItem} data-active={index < 4 ? "true" : "false"}>
                      <span className={styles.planIndex}>{String(index + 1).padStart(2, "0")}</span>
                      <span>{item}</span>
                    </div>
                  ))}
                </div>
              </aside>

              <section className={styles.reportPanel}>
                <div className={styles.panelLabelRow}>
                  <span className={styles.panelLabel}>平台进展</span>
                  <span className={styles.panelMeta}>V1 Ready</span>
                </div>
                <div className={styles.reportHeadline}>
                  任务中心、知识库、
                  <br />
                  报告阅读页和健康页
                  <br />
                  已形成闭环
                </div>
                <div className={styles.progressBar}>
                  <span className={styles.progressFill} />
                </div>
                <div className={styles.findings}>
                  <div className={styles.finding}>
                    <span className={styles.findingTag}>任务编排</span>
                    <p>支持取消、重试、事件回放和阶段化状态。</p>
                  </div>
                  <div className={styles.finding}>
                    <span className={styles.findingTag}>报告交付</span>
                    <p>支持按任务查看引用概览，并导出 Markdown 与 PDF。</p>
                  </div>
                </div>
              </section>

              <aside className={styles.signalPanel}>
                <div className={styles.panelLabelRow}>
                  <span className={styles.panelLabel}>系统信号</span>
                </div>
                {signalRows.map((row) => (
                  <div key={row.label} className={styles.signalItem}>
                    <div>
                      <strong>{row.label}</strong>
                      <p>{row.detail}</p>
                    </div>
                    <span>{row.status}</span>
                  </div>
                ))}
              </aside>
            </div>
          </motion.div>
        </div>
      </section>

      <section id="proof" className={styles.section}>
        <div className={styles.sectionHead}>
          <span className={styles.kicker}>V1 骨架</span>
          <h2 className={`font-display ${styles.sectionTitle}`}>从研究输入到报告交付，页面现在对应完整上线链路，而不是单一 Demo 界面</h2>
        </div>

        <div className={styles.proofGrid}>
          {workflowHighlights.map((item) => (
            <article key={item.title} className={styles.proofItem}>
              <h3 className={`font-display ${styles.proofTitle}`}>{item.title}</h3>
              <p className={styles.proofDescription}>{item.description}</p>
            </article>
          ))}
        </div>
      </section>

      <section id="workflow" className={styles.section}>
        <div className={styles.sectionHead}>
          <span className={styles.kicker}>交付视图</span>
          <h2 className={`font-display ${styles.sectionTitle}`}>任务、知识库、报告和健康页各自承担明确职责，前后端接口已经对应起来</h2>
        </div>

        <div className={`${styles.workflowFrame} glass-panel`}>
          <div className={styles.workflowRail} />
          <div className={styles.workflowList}>
            {pipeline.map((item, index) => (
              <div key={item} className={styles.workflowItem}>
                <span className={`font-display ${styles.workflowIndex}`}>{String(index + 1).padStart(2, "0")}</span>
                <span className={styles.workflowText}>{item}</span>
              </div>
            ))}
          </div>
          <div className={styles.workflowNote}>后续只需在同一前端项目内继续扩展，不需要再新建工作台工程。</div>
        </div>
      </section>
    </main>
  );
}
