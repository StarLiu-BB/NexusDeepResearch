import { defineConfig, loadEnv } from "vite";
import react from "@vitejs/plugin-react";

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), "");
  const devProxyHost = env.DEV_PROXY_HOST || "127.0.0.1";
  const javaTarget = env.VITE_JAVA_ORIGIN || `http://${devProxyHost}:8080`;
  const pythonPort = env.HOST_PYTHON_PORT || "8002";
  const pythonTarget = env.VITE_PYTHON_ORIGIN || `http://${devProxyHost}:${pythonPort}`;

  return {
    plugins: [react()],
    build: {
      rollupOptions: {
        output: {
          manualChunks(id) {
            if (!id.includes("node_modules")) {
              return;
            }

            if (
              id.includes("@react-three/drei") ||
              id.includes("three-stdlib") ||
              id.includes("@react-spring") ||
              id.includes("maath") ||
              id.includes("camera-controls") ||
              id.includes("meshline") ||
              id.includes("troika")
            ) {
              return "drei-stack";
            }

            if (id.includes("@react-three/fiber")) {
              return "fiber-stack";
            }

            if (id.includes("/three/examples/")) {
              return "three-extras";
            }

            if (id.includes("/three/") || id.includes("three-mesh-bvh")) {
              return "three-core";
            }

            if (id.includes("framer-motion")) {
              return "motion-stack";
            }

            if (id.includes("react-markdown") || id.includes("remark-parse") || id.includes("remark-rehype")) {
              return "markdown-stack";
            }

            if (id.includes("@tanstack") || id.includes("zustand")) {
              return "data-stack";
            }

            if (
              id.includes("react-router") ||
              id.includes("/react/") ||
              id.includes("/react-dom/") ||
              id.includes("scheduler")
            ) {
              return "react-core";
            }
          }
        }
      }
    },
    server: {
      host: "0.0.0.0",
      port: 3000,
      strictPort: true,
      proxy: {
        "/api": {
          target: javaTarget,
          changeOrigin: true
        },
        "/python-api": {
          target: pythonTarget,
          changeOrigin: true,
          rewrite: (path) => path.replace(/^\/python-api/, "/api")
        }
      }
    }
  };
});
