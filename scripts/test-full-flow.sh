#!/usr/bin/env bash

set -euo pipefail

JAVA_BASE_URL="${JAVA_BASE_URL:-http://localhost:8080/api/v1}"
TOPIC="${TOPIC:-请基于知识库生成一份关于 AI 医疗应用的研究报告}"
KB_NAME="${KB_NAME:-Full Flow KB}"
USER_ID="${USER_ID:-demo-user}"
TEST_PDF="${TEST_PDF:-test.pdf}"

if ! command -v curl >/dev/null 2>&1; then
  echo "curl is required"
  exit 1
fi

if ! command -v jq >/dev/null 2>&1; then
  echo "jq is required"
  exit 1
fi

if [ ! -f "$TEST_PDF" ]; then
  echo "test PDF not found: $TEST_PDF"
  echo "Set TEST_PDF=/absolute/path/to/test.pdf or place test.pdf in the current directory."
  exit 1
fi

echo "[1/5] Creating knowledge base"
KB_ID="$(
  curl -s -X POST "$JAVA_BASE_URL/knowledge-bases" \
    -H 'Content-Type: application/json' \
    -d "{\"userId\":\"$USER_ID\",\"name\":\"$KB_NAME\"}" | jq -r '.kbId'
)"
echo "KB_ID=$KB_ID"

echo "[2/5] Uploading document"
curl -s -X POST "$JAVA_BASE_URL/knowledge-bases/$KB_ID/docs" \
  -F "file=@$TEST_PDF"
echo

echo "[3/5] Creating research task"
TASK_ID="$(
  curl -s -X POST "$JAVA_BASE_URL/tasks" \
    -H 'Content-Type: application/json' \
    -H "X-User-Id: $USER_ID" \
    -d "{\"topic\":\"$TOPIC\",\"kbId\":\"$KB_ID\"}" | jq -r '.taskId'
)"
echo "TASK_ID=$TASK_ID"

echo "[4/5] Streaming SSE events in background"
STREAM_LOG="$(mktemp)"
curl -N "$JAVA_BASE_URL/tasks/$TASK_ID/stream" >"$STREAM_LOG" 2>&1 &
STREAM_PID=$!
echo "SSE PID=$STREAM_PID"
echo "SSE LOG=$STREAM_LOG"

echo "[5/5] Waiting for report completion"
sleep 60
curl -s "$JAVA_BASE_URL/tasks/$TASK_ID" | jq .

kill "$STREAM_PID" >/dev/null 2>&1 || true
