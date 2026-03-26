#!/usr/bin/env bash
set -euo pipefail

if [[ -z "${DASHSCOPE_API_KEY:-}" ]]; then
  echo "DASHSCOPE_API_KEY is missing."
  exit 1
fi

if [[ -z "${DASHSCOPE_CHAT_BASE_URL:-}" ]]; then
  echo "DASHSCOPE_CHAT_BASE_URL is missing."
  exit 1
fi

curl -sS -X POST "${DASHSCOPE_CHAT_BASE_URL}/chat/completions" \
  -H "Authorization: Bearer ${DASHSCOPE_API_KEY}" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "qwen3.5-plus",
    "messages": [
      {"role": "system", "content": "You are a helpful assistant."},
      {"role": "user", "content": "只回复：dashscope ok"}
    ]
  }'
