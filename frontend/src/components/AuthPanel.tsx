import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { login, register } from "../lib/api";
import { useAppStore } from "../store/appStore";
import styles from "./AuthPanel.module.css";

interface AuthPanelProps {
  title?: string;
  description?: string;
  onSuccess?: () => void;
}

export default function AuthPanel({
  title = "登录后使用研究工作台",
  description = "任务、知识库、报告和 SSE 实时进度现在都基于 JWT 会话。",
  onSuccess
}: AuthPanelProps) {
  const setSession = useAppStore((state) => state.setSession);
  const [mode, setMode] = useState<"login" | "register">("login");
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [displayName, setDisplayName] = useState("");
  const [message, setMessage] = useState<string | null>(null);

  const authMutation = useMutation({
    mutationFn: async () => {
      if (mode === "login") {
        return login({ username, password });
      }
      return register({ username, password, displayName });
    },
    onSuccess: (session) => {
      setSession(session);
      setMessage(null);
      onSuccess?.();
    },
    onError: (error: Error) => {
      setMessage(error.message);
    }
  });

  return (
    <section className={styles.panel}>
      <div className={styles.header}>
        <span className={styles.kicker}>Authentication</span>
        <h2 className={`font-display ${styles.title}`}>{title}</h2>
        <p className={styles.description}>{description}</p>
      </div>

      <form
        className={styles.form}
        onSubmit={(event) => {
          event.preventDefault();
          authMutation.mutate();
        }}
      >
        <label className={styles.field}>
          <span className={styles.label}>用户名</span>
          <input className={styles.input} value={username} onChange={(event) => setUsername(event.target.value)} />
        </label>

        {mode === "register" ? (
          <label className={styles.field}>
            <span className={styles.label}>显示名称</span>
            <input className={styles.input} value={displayName} onChange={(event) => setDisplayName(event.target.value)} />
          </label>
        ) : null}

        <label className={styles.field}>
          <span className={styles.label}>密码</span>
          <input
            className={styles.input}
            type="password"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
          />
        </label>

        {message ? <p className={styles.message}>{message}</p> : null}

        <div className={styles.actions}>
          <button type="submit" className={styles.primaryButton} disabled={authMutation.isPending}>
            {authMutation.isPending ? "处理中..." : mode === "login" ? "登录" : "注册并登录"}
          </button>
          <button
            type="button"
            className={styles.secondaryButton}
            onClick={() => {
              setMode((current) => (current === "login" ? "register" : "login"));
              setMessage(null);
            }}
          >
            {mode === "login" ? "没有账号？去注册" : "已有账号？去登录"}
          </button>
        </div>
      </form>
    </section>
  );
}
