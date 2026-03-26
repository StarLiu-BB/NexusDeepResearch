# API、SSE 与任务状态规范

## 1. API 前缀
所有 REST API 必须统一使用：

```text
/api/v1/
```

## 2. 核心接口
| 方法 | URI | 说明 |
|------|-----|------|
| POST | /api/v1/tasks | 创建研究任务 |
| GET  | /api/v1/tasks/{id}/stream | 订阅任务 SSE |
| GET  | /api/v1/tasks/{id} | 查询任务状态和报告 |
| GET  | /api/v1/tasks | 历史任务分页查询 |
| POST | /api/v1/knowledge-bases | 创建知识库 |
| POST | /api/v1/knowledge-bases/{id}/docs | 上传文档 |

## 3. 任务生命周期
推荐状态流转：

```text
PENDING -> RUNNING -> RETRIEVING -> ANALYZING -> GENERATING_REPORT -> COMPLETED
                                      \-> FAILED
```

要求：
- 状态变化必须持久化
- 关键阶段变化必须推送 SSE
- 失败必须附带可定位的错误消息

## 4. 创建任务接口
### 请求目标
提交研究问题、可选知识库范围和必要上下文，立即返回任务 ID。

### 返回要求
建议返回：
- `taskId`
- `status`
- `createdAt`
- `streamUrl`

原则：
- 不要等待研究结果生成完再响应
- 创建成功后应由异步流程继续执行

## 5. SSE 事件规范
### 连接要求
- 使用 `SseEmitter`
- 超时 5 分钟
- 客户端断开时服务端要清理 emitter

### 事件粒度
每完成一个子任务必须推送一次事件，不能只在开始和结束时推送。

### 事件体建议
```json
{
  "taskId": "task-123",
  "status": "RUNNING",
  "progress": 35,
  "message": "知识库检索完成，开始网络搜索",
  "timestamp": "2026-03-24T10:00:00+08:00"
}
```

### 事件类型建议
- `progress`
- `completed`
- `error`
- `heartbeat`

如果当前阶段不做心跳，也要确保长任务期间能持续发送进度事件。

## 6. 历史任务查询
分页查询接口建议支持：
- `page`
- `size`
- `status`
- `keyword`
- `sort`

返回项至少应包含：
- 任务 ID
- 研究标题或问题摘要
- 当前状态
- 创建时间
- 完成时间

## 7. 文档上传接口
### 幂等要求
- 基于文件 MD5 做重复检测
- 数据库层使用唯一约束兜底
- 如果文件已存在，应明确返回“已存在/已跳过”语义

### 上传后续动作
上传成功后，可异步触发：
- 文本解析
- 切片
- 向量化
- BM25 索引更新

但接口响应必须快速返回，不阻塞到全部完成。

## 8. 限流要求
每个用户每分钟最多 5 个研究任务请求。

实现建议：
- Redis 令牌桶算法
- 超限返回 `429 Too Many Requests`
- 响应体附带清晰错误消息

## 9. 多实例预留
当前 MVP 可以先本机内存维护 emitter。
如果部署为多实例，SSE 事件应通过 Redis Pub/Sub 广播。

## 10. 错误响应建议
错误响应应至少区分：
- 参数校验失败
- 未找到资源
- 限流
- 下游服务失败
- 系统内部异常

避免所有错误都返回统一的泛化消息。
