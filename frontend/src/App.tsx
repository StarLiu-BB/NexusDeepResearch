import { lazy, Suspense } from "react";
import { Navigate, Route, Routes } from "react-router-dom";

const LandingPage = lazy(() => import("./pages/LandingPage"));
const TaskCenterPage = lazy(() => import("./pages/TaskCenterPage"));
const TaskDetailPage = lazy(() => import("./pages/TaskDetailPage"));
const KnowledgeBasePage = lazy(() => import("./pages/KnowledgeBasePage"));
const ReportPage = lazy(() => import("./pages/ReportPage"));
const HealthPage = lazy(() => import("./pages/HealthPage"));

export default function App() {
  return (
    <Suspense
      fallback={
        <main className="app-page" style={{ minHeight: "100vh", display: "grid", placeItems: "center" }}>
          <div className="glass-panel" style={{ padding: "1rem 1.2rem", borderRadius: "1rem" }}>
            正在载入研究界面...
          </div>
        </main>
      }
    >
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/workspace" element={<Navigate to="/tasks" replace />} />
        <Route path="/tasks" element={<TaskCenterPage />} />
        <Route path="/tasks/:taskId" element={<TaskDetailPage />} />
        <Route path="/tasks/:taskId/report" element={<ReportPage />} />
        <Route path="/knowledge-bases" element={<KnowledgeBasePage />} />
        <Route path="/health" element={<HealthPage />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Suspense>
  );
}
