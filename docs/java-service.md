# Java 主服务规范

## 1. 职责定义
Java Spring Boot 3 是系统主入口，必须承担：

- REST API 暴露
- 任务编排与状态机
- LangChain4j Multi-Agent 协作
- SSE 实时推送
- 数据持久化
- 权限、限流、幂等和业务规则控制

## 2. 目录约定
推荐保持如下结构：

```text
java-service/src/main/java/com/nexus/
├── agent/
├── config/
├── controller/
├── dto/
├── entity/
├── repository/
├── service/
└── tool/
```

### 目录职责
- `agent/`：`@AiService` 接口、系统提示词、Agent 组装
- `config/`：`AgentConfig`、`AsyncConfig`、`SecurityConfig`
- `controller/`：REST API 与 SSE Controller
- `dto/`：请求响应对象，避免直接暴露 Entity
- `entity/`：JPA 实体
- `repository/`：JPA Repository
- `service/`：业务逻辑、状态机、异步执行
- `tool/`：`ResearchTools` 等 `@Tool` 定义

## 3. 编码约束
- 优先使用 Lombok：`@Slf4j`、`@Data`、`@Builder`、`@RequiredArgsConstructor`
- Service 层默认 `@Transactional(readOnly = true)`
- 写操作方法显式覆盖为 `@Transactional`
- Controller 只处理参数校验和响应封装，不承接业务编排
- DTO 与 Entity 分离，避免接口层直接暴露数据库模型

## 4. 异步执行规范
### `@Async` 必须放在独立 Service
原因：
- 避免 Spring AOP 自调用失效
- 便于测试和线程池管理

推荐拆分：
- `TaskService`：创建任务、查任务、更新状态
- `AsyncResearchService`：异步执行完整研究流程
- `SseService`：管理 emitter 和事件推送

### 异步异常处理是强制项
每个异步入口必须：

1. `try-catch` 捕获所有异常
2. 记录错误日志
3. 更新任务状态为 `FAILED`
4. 推送 SSE 错误事件
5. 释放关联资源

禁止把异常直接抛出到线程池后不处理。

### 线程池固定要求
自定义线程池，不允许使用 `SimpleAsyncTaskExecutor`。

建议参数：
- corePoolSize = 10
- maxPoolSize = 50
- queueCapacity = 100
- rejectionPolicy = `CallerRunsPolicy`

## 5. Multi-Agent 规范
### Agent 定义方式
统一使用 LangChain4j `@AiService`。

要求：
- 每个 Agent 的职责单一
- Agent 间协作通过 Orchestrator 驱动
- 所有 Agent 使用 `MessageWindowChatMemory`
- 上限为 40 条消息，避免上下文无限膨胀

### 推荐角色拆分
- `OrchestratorAgent`：负责任务拆解、阶段推进、进度控制
- `ResearchAgent`：整合检索结果，形成研究结论
- `AnalysisAgent`：做对比、归因、结构化分析
- `ReportAgent`：输出最终报告

### 系统提示要求
`OrchestratorAgent` 的 `@SystemMessage` 必须明确要求：
- 在关键步骤汇报进度
- 工具调用后总结结果
- 遇到缺失信息时说明缺口
- 不跳过检索与验证步骤

## 6. Tool 规范
所有工具统一放入 `ResearchTools` 或等价工具类，使用 `@Tool` 暴露。

工具职责可以包括：
- 调用 Python 微服务
- 发起外部搜索
- 读取知识库片段
- 写入研究中间结果

原则：
- Tool 方法尽量无状态
- Tool 不直接维护任务生命周期
- Tool 的失败信息必须能回传给上层服务

## 7. SSE 规范
### 基本要求
- 使用 `SseEmitter`
- 单连接超时设置为 5 分钟
- 使用 `ConcurrentHashMap<taskId, SseEmitter>` 或等价结构管理连接

### 推送时机
至少在以下节点推送：

1. 任务创建成功
2. 开始检索
3. 检索完成
4. 开始分析
5. 开始生成报告
6. 任务完成
7. 任务失败

### 事件内容建议
每条事件建议包含：
- `taskId`
- `status`
- `progress`
- `message`
- `timestamp`

## 8. 数据一致性与幂等
### 文档上传
- 使用文件 MD5 做去重键
- 数据库层加唯一约束
- 命中重复时直接返回已有记录或跳过向量化

### 任务创建
如果未来支持客户端幂等键，优先在服务层引入 `requestId` 或等价字段。

## 9. API 约束
- 所有 REST 路径必须带 `/api/v1/`
- 分页查询接口要明确分页参数和排序字段
- 创建类接口返回资源标识与当前状态
- 错误响应要可区分参数错误、限流、系统异常、下游失败

## 10. 禁止事项
- 不要引入 Spring WebFlux 替代当前异步模型
- 不要把 `SseEmitter` 放进全局静态变量
- 不要在 Controller 里直接写复杂编排逻辑
- 不要跳过失败状态持久化
