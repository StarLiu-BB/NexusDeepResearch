import { motion } from "framer-motion";
import { useQuery } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import DeepSpaceScene from "../components/space/DeepSpaceScene";
import { fetchJavaHealth, fetchPythonHealth, fetchRecentTasks } from "../lib/api";
import styles from "./LandingPage.module.css";

function serviceStatus(status?: string) {
  return status === "ok" ? "在线" : "波动中";
}

export default function LandingPage() {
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
    queryKey: ["landing-recent-tasks"],
    queryFn: () => fetchRecentTasks(0, 6),
    refetchInterval: 12000
  });

  const workflowHighlights = [
    {
      title: "先列出研究计划",
      description: "像 Gemini Deep Research 一样，先把问题拆成可执行的计划，而不是直接返回一段成品答案。 "
    },
    {
      title: "研究过程持续可见",
      description: "像 Perplexity 和 OpenAI 的进度展示一样，把当前阶段、正在读取的内容和关键发现持续回流给界面。"
    },
    {
      title: "结果带引用与来源",
      description: "像 OpenAI 和 Claude 的研究输出一样，最终内容必须可核验、可追溯，而不是只有结论。"
    }
  ];

  const pipeline = [
    "上传文档与建立知识库",
    "生成研究计划并确认方向",
    "混合检索与联网补充",
    "流式回传阶段发现",
    "沉淀结构化 Markdown 报告"
  ];

  const signalRows = [
    {
      label: "Java 主服务",
      status: serviceStatus(javaHealthQuery.data?.status),
      detail: javaHealthQuery.data?.llm ? "LLM 连通正常" : "等待健康信号"
    },
    {
      label: "Python 微服务",
      status: serviceStatus(pythonHealthQuery.data?.status),
      detail: pythonHealthQuery.data?.model || "等待模型状态"
    },
    {
      label: "研究任务数",
      status: `${tasksQuery.data?.totalElements ?? 0} 个`,
      detail: "近期任务活动"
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
          <a href="#workflow" className={styles.topbarLink}>
            研究流程
          </a>
          <Link to="/workspace" className={styles.topbarButton}>
            进入工作台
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
            <span className={styles.kicker}>AI 研究工作流</span>
            <h1 className={`font-display ${styles.heroTitle}`}>
              把深度研究
              <br />
              做成一种
              <br />
              可交付的工作流
            </h1>
            <p className={styles.heroDescription}>
              参考 OpenAI、Gemini、Claude 与 Perplexity 的 Deep Research 产品逻辑，Nexus
              不把“研究”包装成聊天入口，而是把计划、检索、进度、来源和报告组织成一套完整系统。
            </p>

            <div className={styles.heroActions}>
              <Link to="/workspace" className={styles.primaryButton}>
                打开研究工作台
              </Link>
              <a href="#proof" className={styles.inlineLink}>
                查看产品逻辑
              </a>
            </div>

            <div className={styles.heroNotes}>
              <span>可修订计划</span>
              <span>实时进度</span>
              <span>引用报告</span>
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
              <span className={styles.chromeTitle}>Deep Research Session</span>
            </div>

            <div className={styles.productShell}>
              <aside className={styles.planPanel}>
                <div className={styles.panelLabelRow}>
                  <span className={styles.panelLabel}>研究计划</span>
                  <span className={styles.panelMeta}>Step 1/5</span>
                </div>
                <div className={styles.planList}>
                  {pipeline.map((item, index) => (
                    <div key={item} className={styles.planItem} data-active={index < 3 ? "true" : "false"}>
                      <span className={styles.planIndex}>{String(index + 1).padStart(2, "0")}</span>
                      <span>{item}</span>
                    </div>
                  ))}
                </div>
              </aside>

              <section className={styles.reportPanel}>
                <div className={styles.panelLabelRow}>
                  <span className={styles.panelLabel}>研究进展</span>
                  <span className={styles.panelMeta}>进行中</span>
                </div>
                <div className={styles.reportHeadline}>
                  正在结合知识库与联网结果
                  <br />
                  生成结构化研究报告
                </div>
                <div className={styles.progressBar}>
                  <span className={styles.progressFill} />
                </div>
                <div className={styles.findings}>
                  <div className={styles.finding}>
                    <span className={styles.findingTag}>关键发现</span>
                    <p>系统已经完成本地材料梳理，并开始补充外部来源。</p>
                  </div>
                  <div className={styles.finding}>
                    <span className={styles.findingTag}>来源引用</span>
                    <p>最终报告会带来源锚点，便于继续复核与深挖。</p>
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
          <span className={styles.kicker}>产品骨架</span>
          <h2 className={`font-display ${styles.sectionTitle}`}>大厂 Deep Research 页面真正成立的，是研究工作流，而不是科技感素材</h2>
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
          <span className={styles.kicker}>研究路径</span>
          <h2 className={`font-display ${styles.sectionTitle}`}>从材料输入到最终报告，页面需要解释清楚每一步是如何发生的</h2>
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
          <div className={styles.workflowNote}>
            前端要像真正的研究产品页一样，把“计划、执行、观察、输出”讲清楚，而不是只摆抽象装饰。
          </div>
        </div>
      </section>

      <section className={styles.section}>
        <div className={styles.sectionHead}>
          <span className={styles.kicker}>运行状态</span>
          <h2 className={`font-display ${styles.sectionTitle}`}>系统信号应该像底层运行信息，而不是营销卡片</h2>
        </div>

        <div className={`${styles.signalBoard} glass-panel`}>
          {signalRows.map((row) => (
            <div key={row.label} className={styles.signalRow}>
              <div>
                <strong className={styles.signalName}>{row.label}</strong>
                <p className={styles.signalDetail}>{row.detail}</p>
              </div>
              <span className={`font-display ${styles.signalValue}`}>{row.status}</span>
            </div>
          ))}
        </div>
      </section>

      <footer className={styles.footer}>
        <div className={`${styles.footerPanel} glass-panel`}>
          <div>
            <span className={styles.kicker}>Workspace</span>
            <h2 className={`font-display ${styles.footerTitle}`}>进入工作台，直接看计划、进度、报告和历史任务如何协同</h2>
          </div>
          <Link to="/workspace" className={styles.primaryButton}>
            进入研究工作台
          </Link>
        </div>
      </footer>
    </main>
  );
}
