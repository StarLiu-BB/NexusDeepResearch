import { lazy, Suspense } from "react";
import { Navigate, Route, Routes } from "react-router-dom";

const LandingPage = lazy(() => import("./pages/LandingPage"));
const WorkspacePage = lazy(() => import("./pages/WorkspacePage"));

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
        <Route path="/workspace" element={<WorkspacePage />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Suspense>
  );
}
