import type { ReactNode } from "react";
import { NavLink, useNavigate } from "react-router-dom";
import DeepSpaceScene from "./space/DeepSpaceScene";
import { useAppStore } from "../store/appStore";
import styles from "./AppShell.module.css";

interface AppShellProps {
  title: string;
  subtitle: string;
  children: ReactNode;
  actions?: ReactNode;
}

const navItems = [
  { to: "/tasks", label: "任务中心" },
  { to: "/knowledge-bases", label: "知识库" },
  { to: "/health", label: "系统健康" }
];

export default function AppShell({ title, subtitle, children, actions }: AppShellProps) {
  const navigate = useNavigate();
  const user = useAppStore((state) => state.user);
  const activeTaskId = useAppStore((state) => state.activeTaskId);
  const clearSession = useAppStore((state) => state.clearSession);

  return (
    <main className={styles.page}>
      <DeepSpaceScene className={styles.sceneLayer} variant="workspace" />

      <header className={styles.topbar}>
        <div className={styles.brand}>
          <span className={styles.brandMark}>Nexus DeepResearch</span>
          <h1 className={`font-display ${styles.title}`}>{title}</h1>
          <p className={styles.subtitle}>{subtitle}</p>
        </div>

        <div className={styles.topbarRight}>
          <nav className={styles.nav}>
            {navItems.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                className={styles.navLink}
                data-active={window.location.pathname.startsWith(item.to) ? "true" : "false"}
              >
                {item.label}
              </NavLink>
            ))}
            {activeTaskId ? (
              <NavLink
                to={`/tasks/${activeTaskId}`}
                className={styles.navLink}
                data-active={window.location.pathname === `/tasks/${activeTaskId}` ? "true" : "false"}
              >
                当前任务
              </NavLink>
            ) : null}
          </nav>

          {actions}

          {user ? (
            <>
              <div className={styles.userPill}>
                <div className={styles.userMeta}>
                  <span className={styles.userName}>{user.displayName}</span>
                  <span className={styles.userRole}>{user.role}</span>
                </div>
              </div>
              <button
                type="button"
                className={styles.ghostButton}
                onClick={() => {
                  clearSession();
                  navigate("/");
                }}
              >
                退出登录
              </button>
            </>
          ) : (
            <button type="button" className={styles.primaryButton} onClick={() => navigate("/tasks")}> 
              登录后开始研究
            </button>
          )}
        </div>
      </header>

      <div className={styles.content}>
        <section className={styles.headerCard}>{children}</section>
      </div>
    </main>
  );
}
