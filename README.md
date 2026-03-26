# Nexus DeepResearch

![Java](https://img.shields.io/badge/Java-Spring_Boot_3-6DB33F?logo=springboot&logoColor=white)
![Python](https://img.shields.io/badge/Python-FastAPI-009688?logo=fastapi&logoColor=white)
![Milvus](https://img.shields.io/badge/Vector_DB-Milvus_2.4-00B3FF)
![Redis](https://img.shields.io/badge/Cache-Redis_7-DC382D?logo=redis&logoColor=white)
![MySQL](https://img.shields.io/badge/Database-MySQL_8-4479A1?logo=mysql&logoColor=white)

面向深度研究场景的 AI Agent 平台，采用 `Java Spring Boot + Python FastAPI` 双语言微服务架构，把知识库摄取、混合检索、Multi-Agent 编排、联网搜索和 SSE 实时进度流串成一条完整研究链路。

适合用来实现类似 Perplexity Deep Research / ChatGPT Deep Research 的研究助理系统：上传资料、发起研究、实时观察执行过程，并最终产出结构化 Markdown 报告。

## 项目亮点

- 双语言微服务拆分：Java 负责 API 网关、任务编排、SSE 和 Agent 工具调用，Python 专注 PDF 解析、向量化、BM25 与 Milvus 检索。
- RAG 管道完整：`HyDE -> 向量检索 -> BM25 -> RRF 融合 -> Cross-Encoder 重排序`，不是只做一个简单向量搜索 Demo。
- 研究过程可观察：任务创建后立即异步执行，前端通过 SSE 实时看到阶段推进、活动流和最终报告。
- 工程化可部署：MySQL、Redis、Milvus、Java 服务、Python 服务全部通过 Docker Compose 一键拉起。

## GitHub 简介

可直接用作 GitHub 仓库描述：

`AI Deep Research platform built with Spring Boot, FastAPI, Milvus and Redis, featuring hybrid RAG, multi-agent orchestration and SSE streaming reports.`

## 演示效果

- 用户上传 PDF 到知识库后，可直接创建研究任务。
- Java OrchestratorAgent 会调用知识库检索、联网搜索和进度汇报工具，前端可通过 SSE 实时看到阶段进度。
- 任务完成后，接口返回结构化 Markdown 报告，适合直接展示在研究报告页。

## 架构图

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
       │     │                           │
┌──────▼─┐ ┌─▼────────┐         ┌────────▼─────────┐
│ MySQL  │ │  Redis   │         │ Milvus 2.4       │
│ 3306   │ │ 6379     │         │ 19530 / 9091     │
└────────┘ └──────────┘         └──────────────────┘
```

## 项目结构

```text
.
├── frontend/           # React + Vite 前端工作台
├── java-service/       # Spring Boot 主服务
├── python-service/     # FastAPI AI 计算微服务
├── docker-compose.yml  # 基础设施 + 应用服务编排
├── .env.example        # 环境变量示例
├── scripts/            # 启停、验收脚本
└── README.md
```

## 快速启动

### 1. 准备环境变量

```bash
cp .env.example .env
```

至少需要配置阿里云 DashScope 凭证：
- `DASHSCOPE_API_KEY`

可选：
- `TAVILY_API_KEY`，用于联网搜索真实结果
- `APP_*` 变量用于容器内服务互联，默认值已经适配 Docker Compose，一般不需要改成 `localhost`
- `HOST_PYTHON_PORT`，如果宿主机 `8001` 已被其它程序占用，可改成例如 `8002`

### 2. 一键启动全部服务

```bash
docker compose up -d --build
docker compose ps
```

第一次启动会更慢一些：
- `java-service` 会在镜像构建阶段重新打包 Spring Boot
- `python-service` 首次检索或重排时会下载本地模型

启动后包含：
- `mysql`
- `redis`
- `milvus`
- `python-service`
- `java-service`

### 3. 启动前端

```bash
cd frontend
cp .env.example .env
npm install
npm run dev
```

默认地址：
- Frontend: [http://localhost:3000](http://localhost:3000)
- Workspace: [http://localhost:3000/workspace](http://localhost:3000/workspace)

前端环境变量：
- `DEV_PROXY_HOST`：Vite 开发代理目标主机，宿主机开发默认 `127.0.0.1`
- `HOST_PYTHON_PORT`：Vite 开发代理转发到 Python 服务的宿主机端口，默认 `8002`
- `VITE_API_BASE_URL`：默认 `/api`，开发时通过 Vite 代理到 Java 服务
- `VITE_JAVA_ORIGIN`：非代理场景下的 Java 服务地址
- `VITE_PYTHON_ORIGIN`：非代理场景下的 Python 服务地址，默认可指向 `http://127.0.0.1:8002`

如果你把前端 dev server 也放进 Docker 里跑，需要把 `DEV_PROXY_HOST` 改成 `host.docker.internal`，并在容器启动时附加 `--add-host=host.docker.internal:host-gateway`。

### 4. 打开接口文档

- Swagger UI: [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)
- OpenAPI JSON: [http://localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs)
- Python Health: [http://localhost:8001/api/health](http://localhost:8001/api/health)
- Java LLM Health: [http://localhost:8080/api/v1/health](http://localhost:8080/api/v1/health)

如果你把 `HOST_PYTHON_PORT` 改掉了，请把上面的 Python 地址同步替换成对应端口。

## 任务流验证

### 全流程脚本

```bash
TEST_PDF=/absolute/path/to/test.pdf ./scripts/test-full-flow.sh
```

脚本会执行：
1. 创建知识库
2. 上传文档
3. 创建研究任务
4. 后台订阅 SSE
5. 等待后查询报告

### 限流验证

同一个 `X-User-Id` 连续请求 6 次，第 6 次应返回 429：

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

## 本地开发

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

### Java 服务

```bash
cd java-service
mvn spring-boot:run
```

关键文件：
- `java-service/src/main/resources/application.yml`
- `java-service/src/main/resources/sql/init.sql`

### Python 服务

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

## 默认配置

- MySQL DB: `nexus_research`
- MySQL User: `nexus`
- MySQL Password: `nexus123`
- Redis: `localhost:6380`
- Java API: `http://localhost:8080`
- Python API: `http://localhost:8001`

## 简历写法

- 设计并实现了 Java Spring Boot + Python FastAPI 双语言 AI Research Agent 平台，完成知识库摄取、混合检索、Agent 编排与 SSE 实时推送全链路。
- 基于 Milvus + BM25 + HyDE + Cross-Encoder 构建三级 RAG 检索管道，并通过 Redis 令牌桶限流和 Docker Compose 提升工程可用性。
- 将多智能体研究流程工程化为可容器化部署的微服务系统，支持 Swagger 文档、异步任务、进度订阅和结构化 Markdown 报告输出。

## 停止服务

```bash
docker compose down
```
