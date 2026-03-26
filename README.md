<div align="center">
  <img src="./docs/screenshots/hero-banner.svg" alt="Nexus DeepResearch banner" width="100%" />
  <h1>Nexus DeepResearch</h1>
  <p><strong>面向深度研究场景的 AI Agent 平台</strong></p>
  <p><strong>An AI research agent platform for deep research workflows</strong></p>

  <p>
    <img src="https://img.shields.io/badge/Java-Spring_Boot_3-6DB33F?logo=springboot&logoColor=white" alt="Java Spring Boot 3" />
    <img src="https://img.shields.io/badge/Python-FastAPI-009688?logo=fastapi&logoColor=white" alt="Python FastAPI" />
    <img src="https://img.shields.io/badge/Vector_DB-Milvus_2.4-00B3FF" alt="Milvus 2.4" />
    <img src="https://img.shields.io/badge/Cache-Redis_7-DC382D?logo=redis&logoColor=white" alt="Redis 7" />
    <img src="https://img.shields.io/badge/Database-MySQL_8-4479A1?logo=mysql&logoColor=white" alt="MySQL 8" />
  </p>
</div>

## 简介 | Overview

**中文**

Nexus DeepResearch 是一个模仿 Perplexity Deep Research / ChatGPT Deep Research 工作流的工程化项目。它把知识库摄取、混合检索、联网搜索、Multi-Agent 编排和 SSE 实时进度流整合成一条完整研究链路，目标不是做一个演示级聊天页面，而是做一个可部署、可扩展的研究系统。

**English**

Nexus DeepResearch is an engineering-oriented AI research agent platform inspired by products like Perplexity Deep Research and ChatGPT Deep Research. It combines document ingestion, hybrid retrieval, web search, multi-agent orchestration, and SSE-based live progress streaming into a production-style workflow instead of a toy chat demo.

## 核心亮点 | Highlights

- **双语言微服务 / Dual-service architecture**: Java Spring Boot handles API gateway, task orchestration, SSE, and agent tools, while Python FastAPI focuses on PDF parsing, embeddings, BM25, reranking, and Milvus operations.
- **完整 RAG 管道 / Full RAG pipeline**: `HyDE -> Vector Search -> BM25 -> RRF Fusion -> Cross-Encoder Rerank`, not just a single-vector search demo.
- **实时研究过程 / Observable execution**: tasks start asynchronously and stream progress to the frontend through SSE.
- **工程化部署 / Deployment-ready stack**: MySQL, Redis, Milvus, Java service, Python service, and frontend can all be started in a structured local environment.

## 界面预览 | Screenshots

<table>
  <tr>
    <td width="50%">
      <img src="./docs/screenshots/workspace-preview.svg" alt="Workspace preview" />
    </td>
    <td width="50%">
      <img src="./docs/screenshots/pipeline-preview.svg" alt="Pipeline preview" />
    </td>
  </tr>
  <tr>
    <td valign="top">
      <strong>研究工作台 / Research Workspace</strong><br />
      左侧控制台、中间报告画布、右侧计划与活动流，适合展示研究任务的执行过程和最终结果。
    </td>
    <td valign="top">
      <strong>研究链路 / Research Pipeline</strong><br />
      从文档摄取到检索增强，再到 Agent 执行和 Markdown 报告输出，链路完整清晰。
    </td>
  </tr>
</table>

## 使用场景 | What It Is Good For

- 上传 PDF 或资料文档，构建本地知识库
- 通过混合检索增强研究任务上下文
- 发起一个研究主题，观察 Agent 实时推进
- 输出可阅读、可复核的 Markdown 研究报告
- 作为 AI Agent、RAG、SSE、微服务拆分的项目作品集或工程模板

## 技术架构 | Architecture

```text
┌────────────────────┐
│   React Frontend   │
│   localhost:3000   │
└─────────┬──────────┘
          │ HTTP + SSE
┌─────────▼──────────┐         ┌────────────────────┐
│ Java Spring Boot   │  HTTP   │ Python FastAPI     │
│ java-service:8080  ├────────►│ python-service:8001│
│ API / Agent / SSE  │         │ PDF / RAG / Milvus │
└──────┬─────┬───────┘         └─────────┬──────────┘
       │     │                           │
┌──────▼─┐ ┌─▼────────┐         ┌────────▼─────────┐
│ MySQL  │ │ Redis    │         │ Milvus 2.4       │
│ 3306   │ │ 6379     │         │ 19530 / 9091     │
└────────┘ └──────────┘         └──────────────────┘
```

### 服务职责 | Service Responsibilities

- `frontend/`: React + Vite 工作台和 Landing 页
- `java-service/`: API 网关、任务状态、限流、Agent 编排、SSE 推送
- `python-service/`: PDF 解析、BAAI/bge-m3 向量化、BM25 索引、Milvus 写入与检索
- `docker-compose.yml`: 基础设施和服务编排入口

## 研究链路 | Research Flow

1. 创建知识库并上传 PDF
2. Python 服务切分文档、向量化、写入 Milvus，并构建 BM25 索引
3. Java 服务创建研究任务，异步调用 Orchestrator Agent
4. Agent 通过知识库检索工具和联网搜索工具收集上下文
5. 前端通过 SSE 接收阶段进度
6. 系统生成结构化 Markdown 报告并持久化任务结果

## 快速开始 | Quick Start

### 1. 准备环境变量 | Prepare env vars

```bash
cp .env.example .env
```

至少需要配置：

- `DASHSCOPE_API_KEY`

可选配置：

- `TAVILY_API_KEY`
- `APP_*` 容器互联变量
- `HOST_PYTHON_PORT`，如果宿主机 `8001` 被占用

### 2. 启动后端与基础设施 | Start backend and infrastructure

```bash
docker compose up -d --build
docker compose ps
```

启动后包含：

- `mysql`
- `redis`
- `milvus`
- `python-service`
- `java-service`

### 3. 启动前端 | Start frontend

```bash
cd frontend
cp .env.example .env
npm install
npm run dev
```

默认地址：

- Frontend: [http://localhost:3000](http://localhost:3000)
- Workspace: [http://localhost:3000/workspace](http://localhost:3000/workspace)
- Swagger UI: [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)

## 本地开发 | Local Development

### Frontend

```bash
cd frontend
npm install
npm run dev
```

关键文件：

- `frontend/src/pages/LandingPage.tsx`
- `frontend/src/pages/WorkspacePage.tsx`
- `frontend/src/components/space/DeepSpaceScene.tsx`
- `frontend/vite.config.ts`

### Java Service

```bash
cd java-service
mvn spring-boot:run
```

关键文件：

- `java-service/src/main/resources/application.yml`
- `java-service/src/main/resources/sql/init.sql`

### Python Service

```bash
cd python-service
python3.11 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
uvicorn main:app --host 0.0.0.0 --port 8001 --reload
```

关键文件：

- `python-service/main.py`
- `python-service/requirements.txt`
- `python-service/bm25_indexes/`

## API 与验证 | API and Verification

### 接口入口 | API entry points

- Swagger UI: [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)
- OpenAPI JSON: [http://localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs)
- Java Health: [http://localhost:8080/api/v1/health](http://localhost:8080/api/v1/health)
- Python Health: [http://localhost:8001/api/health](http://localhost:8001/api/health)

### 全流程脚本 | End-to-end script

```bash
TEST_PDF=/absolute/path/to/test.pdf ./scripts/test-full-flow.sh
```

脚本会执行：

1. 创建知识库
2. 上传文档
3. 创建研究任务
4. 后台订阅 SSE
5. 等待后查询报告

### 限流验证 | Rate limit check

```bash
for i in 1 2 3 4 5 6; do
  curl -i -X POST http://localhost:8080/api/v1/tasks \
    -H 'Content-Type: application/json' \
    -H 'X-User-Id: demo-user' \
    -d '{"topic":"测试限流","kbId":"请替换成真实知识库ID"}'
done
```

预期第 6 次返回：

```json
{"error":"请求过于频繁，请1分钟后重试"}
```

## 项目结构 | Repository Layout

```text
.
├── frontend/           # React + Vite frontend
├── java-service/       # Spring Boot main service
├── python-service/     # FastAPI AI compute service
├── docs/               # Architecture and implementation notes
├── scripts/            # Bootstrap and verification scripts
├── docker-compose.yml
├── .env.example
└── README.md
```

## 文档索引 | Docs Index

- [架构说明](./docs/architecture.md)
- [API 与 SSE 说明](./docs/api-and-sse.md)
- [Java 服务说明](./docs/java-service.md)
- [Python RAG 服务说明](./docs/python-rag-service.md)
- [测试、安全与运维](./docs/testing-security-ops.md)
- [项目启动检查清单](./docs/project-bootstrap-checklist.md)

## 简历写法 | Resume Bullets

- 设计并实现了 Java Spring Boot + Python FastAPI 双语言 AI Research Agent 平台，完成知识库摄取、混合检索、Agent 编排与 SSE 实时推送全链路。
- 基于 Milvus + BM25 + HyDE + Cross-Encoder 构建完整 RAG 检索管道，并通过 Redis 令牌桶限流和异步任务机制提升工程可用性。
- 将多智能体研究流程工程化为可容器化部署的微服务系统，支持 Swagger 文档、任务历史、实时进度订阅和结构化 Markdown 报告输出。

## 仓库简介建议 | Suggested GitHub Description

`AI Deep Research platform built with Spring Boot, FastAPI, Milvus and Redis, featuring hybrid RAG, multi-agent orchestration and SSE streaming reports.`

## 停止服务 | Stop Services

```bash
docker compose down
```
