# 架构与边界

## 1. 系统目标
Nexus DeepResearch 的核心目标不是单点问答，而是把一次研究任务拆成可观测、可回放、可扩展的流水线：

1. 接收研究任务
2. 触发知识库与网络信息收集
3. 组织多 Agent 协同分析
4. 生成结构化研究报告
5. 通过 SSE 持续反馈进度

## 2. 技术栈分层
### Java Spring Boot 3
职责：
- API 网关
- 任务编排
- Multi-Agent 协作
- 任务状态管理
- SSE 推送
- 业务规则与权限控制

不负责：
- PDF 解析细节
- 向量化实现
- BM25 建索引实现
- Milvus 底层写入细节

### Python FastAPI
职责：
- PDF 文本提取
- 本地模型推理
- BGE-M3 向量化
- BM25 索引构建
- 重排序模型推理
- Milvus 数据写入或检索计算

不负责：
- 研究任务编排
- 用户态业务规则
- 任务状态机
- SSE 通知

### 基础设施
- Milvus 2.4：向量检索
- MySQL 8：任务、知识库、文档元数据、报告结果
- Redis 7：缓存、限流、任务状态辅助、SSE 广播预留

## 3. 推荐调用链路
```text
Client
  -> Java /api/v1/tasks
  -> TaskService 创建任务
  -> AsyncResearchService 异步执行
  -> OrchestratorAgent 调度子 Agent
  -> ResearchTools 调用:
     - Java 内部工具
     - Python RAG 微服务
     - 外部搜索能力
  -> TaskService 持久化状态/报告
  -> SseEmitter 持续推送进度
```

## 4. 服务边界原则
### 业务编排只在 Java
任何“下一步做什么”“什么时候任务失败”“报告何时可见”这类问题，都属于 Java 主服务职责。

### AI 计算只在 Python
任何“如何解析 PDF”“如何向量化”“如何做 BM25”“如何重排序”这类问题，都属于 Python 微服务职责。

### 状态真相源在 MySQL
任务最终状态、报告内容、文档去重记录都应以数据库为准。Redis 可以加速，但不能成为唯一真相源。

## 5. 核心业务对象
建议至少围绕以下对象建模：

- `ResearchTask`：研究任务
- `ResearchReport`：最终报告
- `KnowledgeBase`：知识库
- `KnowledgeDocument`：知识库文档
- `TaskEvent` 或等价事件模型：进度、错误、里程碑

## 6. 典型任务阶段
建议任务状态最少覆盖：

1. `PENDING`
2. `RUNNING`
3. `RETRIEVING`
4. `ANALYZING`
5. `GENERATING_REPORT`
6. `COMPLETED`
7. `FAILED`

如果要简化枚举，也至少要保留：
- 待执行
- 执行中
- 已完成
- 已失败

## 7. 设计红线
- 不允许把 Java 编排逻辑复制一份到 Python。
- 不允许用同步长请求代替异步任务 + SSE。
- 不允许把检索能力降级成“只有向量召回，没有关键词检索和重排”。
- 不允许把临时缓存当成唯一持久化来源。

## 8. 后续扩展点
为后续迭代预留但当前可先按 MVP 处理：

- Redis Pub/Sub 做多实例 SSE 广播
- 外部搜索源扩展
- Agent 角色细分
- 报告模板多样化
- 任务取消与超时恢复
