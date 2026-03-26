# Python RAG 微服务规范

## 1. 服务定位
Python FastAPI 微服务只负责 AI 计算与检索能力，不承担业务编排。

负责范围：
- PDF 解析
- 文本切分
- BGE-M3 向量化
- BM25 索引构建与查询
- Milvus 检索或写入
- Cross-Encoder 重排序

不负责：
- 任务状态流转
- 用户权限
- SSE 推送
- 业务报告编排

## 2. 技术约束
- Web 框架：FastAPI
- Embedding 模型：`BAAI/bge-m3`
- Reranker 模型：`BAAI/bge-reranker-v2-m3`
- BM25 索引目录：`bm25_indexes/{kb_id}.pkl`

任何替换都需要充分理由，不能默认切换到托管 embedding 服务。

## 3. RAG 流程是硬约束
每次实现检索功能时，必须按以下顺序执行，不能省略：

1. HyDE
2. Hybrid Search
3. RRF 融合
4. Cross-Encoder 重排序

### 3.1 HyDE
先由 LLM 生成假设答案，再用该答案生成嵌入用于向量检索。

目标：
- 改善短 query 的召回质量
- 提高语义检索稳定性

### 3.2 Hybrid Search
并行执行两路召回：
- Milvus 向量检索，度量为 `COSINE`
- BM25 关键词检索

向量索引建议使用 HNSW。

### 3.3 RRF 融合
统一采用 RRF 公式：

```text
score += 1 / (60 + rank)
```

要求：
- 只看排名，不看原始分数
- 对向量检索和 BM25 结果统一融合

### 3.4 Cross-Encoder 重排序
对融合后的 Top10 使用 `BAAI/bge-reranker-v2-m3` 精排，最终返回 Top5。

禁止：
- 直接跳过 reranker
- 只用向量分数决定最终顺序

## 4. 文档处理规范
### PDF 解析
解析后的文本需要保留：
- 页码信息
- 原始文档来源
- 切片顺序

### 文本切片
切片策略要兼顾：
- 语义完整性
- 向量长度可控
- 页码或段落可追踪

建议保留 metadata：
- `kb_id`
- `doc_id`
- `file_name`
- `page`
- `chunk_index`
- `file_hash`

## 5. 批处理规范
- 向量化批次上限 32
- 大文档处理时避免一次性全部进显存
- 出现 OOM 风险时优先降低 batch，而不是修改模型

## 6. BM25 索引规范
- 序列化路径固定为 `bm25_indexes/{kb_id}.pkl`
- 知识库重建索引时要覆盖或原子替换旧文件
- 索引内容应与数据库中文档集合保持一致

## 7. 接口返回规范
所有接口统一返回 JSON，对外格式至少包含：

```json
{"status": "success"}
```

或：

```json
{"status": "error", "message": "reason"}
```

建议成功响应同时返回：
- `data`
- `message`
- `trace_id` 或等价调试字段

## 8. 异常处理原则
- 不向上游暴露难以理解的底层堆栈
- 返回结构化错误信息
- 日志中记录模型调用耗时、检索耗时和文档规模

## 9. 性能与资源控制
- 模型实例尽量复用，避免每次请求重复加载
- 大批量导入时区分“解析”“切片”“向量化”“入库”阶段日志
- Python 服务只输出计算结果，不维护业务状态

## 10. 禁止事项
- 不要在 Python 服务里写任务编排逻辑
- 不要使用 OpenAI Embedding 替代本地 BGE-M3
- 不要省略 BM25 或 RRF
- 不要把 reranker 从链路中移除
