# Nexus DeepResearch — Agent 入口手册

本文件只作为项目协作入口、决策优先级说明和导航索引使用。
具体实现规范请进入对应专题文档，不再把所有规则堆在单一文件里。

## 1. 项目定位
这是一个类 Perplexity Deep Research 的 AI 研究助理平台。
目标是让用户提交研究课题后，由系统自动完成：

1. 知识库检索
2. 网络搜索
3. 多 Agent 推理分析
4. 结构化报告生成
5. SSE 实时进度推送

## 2. 阅读顺序
开始任何实现前，先读本文件，再按任务类型进入对应文档：

1. 架构与边界：`docs/architecture.md`
2. Java 主服务：`docs/java-service.md`
3. Python RAG 微服务：`docs/python-rag-service.md`
4. API、SSE 与任务状态：`docs/api-and-sse.md`
5. 测试、安全与运维：`docs/testing-security-ops.md`
6. 开发前环境准备：`docs/project-bootstrap-checklist.md`

## 2.1 项目 Skills
仓库内提供了一组项目专用 Codex skills，适合在 Task Prompt 里显式调用：

- `skills/spring-boot-langchain4j`
- `skills/fastapi-langchain`
- `skills/milvus-vector-db`
- `skills/sse-async-spring`
- `skills/redis-rate-limit`
- `skills/docker-compose-stack`

推荐调用方式：
- Java Agent 编排改动：`$spring-boot-langchain4j`
- Python 微服务改动：`$fastapi-langchain`
- Milvus 检索或索引改动：`$milvus-vector-db`
- SSE 和异步执行改动：`$sse-async-spring`
- Redis 限流改动：`$redis-rate-limit`
- 基础设施和容器编排改动：`$docker-compose-stack`

## 3. 决策优先级
如果多个文档出现交叉，按以下优先级执行：

1. `AGENTS.md`
2. 具体专题文档
3. 目录内现有代码风格
4. 通用框架默认惯例

## 4. 不可违背的顶层约束
- Java 主服务必须使用 Spring Boot 3，承担 API 网关、Multi-Agent 编排和 SSE 推送。
- Python 服务只负责 AI 计算，不承载业务编排，不复制 Java 侧业务状态机。
- 检索链路必须保留完整 RAG 流程：HyDE -> Hybrid Search -> RRF -> Cross-Encoder Re-rank。
- Java 侧 Multi-Agent 统一采用 LangChain4j `@AiService` 风格。
- SSE 必须使用 `SseEmitter`，不能改成 Spring WebFlux。
- 所有 REST API 统一使用 `/api/v1/` 前缀。
- 嵌入模型固定为本地 `BAAI/bge-m3`，不得切回 OpenAI Embedding。
- 重排序模型固定为 `BAAI/bge-reranker-v2-m3`，不得省略。
- 所有密钥必须来自环境变量，严禁硬编码。

## 5. 按任务选择文档
### 做 Java 主服务改动时
必读：`docs/java-service.md`

重点关注：
- `@Async` 放置位置
- 事务边界
- Agent 定义方式
- SSE 推送时机
- Service / Controller / Entity / DTO 分层

### 做检索、向量化、文档解析时
必读：`docs/python-rag-service.md`

重点关注：
- 模型与批处理上限
- BM25 索引落盘规范
- RAG 顺序不可简化
- Python 接口返回结构

### 做接口或前后端联调时
必读：`docs/api-and-sse.md`

重点关注：
- 任务生命周期
- SSE 事件格式
- API 路由与语义
- 幂等与限流约束

### 做测试、环境配置或基础设施联调时
必读：`docs/testing-security-ops.md`
建议同时阅读：`docs/project-bootstrap-checklist.md`

重点关注：
- 单元测试覆盖要求
- Testcontainers 使用范围
- 环境变量清单
- 安全与运维边界

## 6. 目录基线
项目目标目录如下，实际落地应尽量贴近此结构：

```text
nexus-deepresearch/
├── AGENTS.md
├── docker-compose.yml
├── docs/
│   ├── architecture.md
│   ├── java-service.md
│   ├── python-rag-service.md
│   ├── api-and-sse.md
│   └── testing-security-ops.md
├── skills/
│   ├── spring-boot-langchain4j/
│   ├── fastapi-langchain/
│   ├── milvus-vector-db/
│   ├── sse-async-spring/
│   ├── redis-rate-limit/
│   └── docker-compose-stack/
├── java-service/
│   └── src/
└── python-service/
    └── main.py
```

## 7. 对 Agent 的执行要求
- 开始编码前，先确认本次改动落在哪个子系统。
- 涉及 Java + Python 协同时，至少同时读取两个专题文档再动手。
- 涉及检索能力时，不允许只实现向量检索后就停止，必须补完整个检索链路。
- 涉及异步任务时，必须同时考虑任务状态更新和 SSE 推送。
- 涉及上传、向量化、任务创建时，必须明确幂等性策略。

## 8. 禁止事项
- 不要使用 Spring WebFlux 取代 `@Async + SseEmitter`
- 不要用全局变量保存 `SseEmitter`
- 不要把业务逻辑下沉到 Python 微服务
- 不要跳过 Cross-Encoder 重排序
- 不要在代码里硬编码 API Key
- 不要绕开 `/api/v1/` 路由前缀
