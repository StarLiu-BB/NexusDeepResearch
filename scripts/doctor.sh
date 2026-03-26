#!/usr/bin/env bash
set -euo pipefail

echo "== Toolchain =="
command -v brew >/dev/null 2>&1 && brew --version | head -n 1 || echo "brew: missing"
command -v java >/dev/null 2>&1 && java -version || echo "java: missing"
command -v mvn >/dev/null 2>&1 && mvn -version | head -n 3 || echo "maven: missing"
command -v python3.11 >/dev/null 2>&1 && python3.11 --version || echo "python3.11: missing"
command -v docker >/dev/null 2>&1 && docker --version || echo "docker: missing"
command -v docker >/dev/null 2>&1 && docker compose version || true

echo
echo "== Important env vars =="
printf 'DASHSCOPE_API_KEY=%s\n' "${DASHSCOPE_API_KEY:-<missing>}"
printf 'DASHSCOPE_CHAT_BASE_URL=%s\n' "${DASHSCOPE_CHAT_BASE_URL:-<missing>}"
printf 'DASHSCOPE_RESPONSES_BASE_URL=%s\n' "${DASHSCOPE_RESPONSES_BASE_URL:-<missing>}"

echo
echo "== Recommended Java target =="
echo "Project should run on Java 17 for Spring Boot + LangChain4j compatibility."
