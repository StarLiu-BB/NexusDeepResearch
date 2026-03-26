# 项目启动前环境配置清单

本清单面向当前仓库的本地开发启动。
适用环境：

- macOS
- Apple Silicon (`arm64`)
- Java 17
- Python 3.11
- 阿里云百炼 API

建议按顺序执行，不要跳步骤。

## 1. 先确认总体目标
在开始写业务代码前，你要先做到这 4 件事：

1. 本机工具链可用
2. 阿里云百炼 API 可调用
3. MySQL、Redis、Milvus 可本地启动
4. 本地 Python 能加载 `bge-m3` 和 `bge-reranker-v2-m3`

如果这 4 件事没打通，不要进入 Multi-Agent 和 RAG 业务开发。

## 2. 安装本机工具链
建议使用 Homebrew。

如果你希望仓库里直接有可执行脚本，可以使用：

```bash
./scripts/bootstrap-macos.sh
./scripts/doctor.sh
```

### 2.1 安装 Homebrew
如果还没装：

```bash
/bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"
```

安装完成后执行：

```bash
brew --version
```

### 2.2 安装 JDK 17
```bash
brew install openjdk@17
```

验证：

```bash
java -version
javac -version
```

期望主版本是 `17`。

如果 `mvn -version` 仍然显示别的 Java 版本，把下面两行加入 `~/.zshrc`：

```bash
export JAVA_HOME="$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$PATH"
```

### 2.3 安装 Maven
```bash
brew install maven
```

验证：

```bash
mvn -version
```

### 2.4 安装 Python 3.11
```bash
brew install python@3.11
```

验证：

```bash
python3.11 --version
pip3.11 --version
```

### 2.5 安装 Docker Desktop
```bash
brew install --cask docker
```

安装后手动打开 Docker Desktop，直到状态变为 Running。

验证：

```bash
docker --version
docker compose version
```

### 2.6 建议安装的辅助工具
```bash
brew install mysql-client redis
```

验证：

```bash
mysql --version
redis-cli --version
```

## 3. 配置阿里云百炼 API
### 3.1 开通百炼并获取 API Key
你需要先在阿里云百炼控制台创建 API Key。

必须注意：
- 北京和新加坡地域的 API Key 不通用
- Base URL 也跟地域绑定
- 本项目建议先固定使用北京地域

### 3.2 在 macOS Zsh 中配置环境变量
你的当前 shell 是 `zsh`，所以配置到 `~/.zshrc`。

编辑：

```bash
nano ~/.zshrc
```

追加：

```bash
export DASHSCOPE_API_KEY="你的百炼API_KEY"
export DASHSCOPE_CHAT_BASE_URL="https://dashscope.aliyuncs.com/compatible-mode/v1"
export DASHSCOPE_RESPONSES_BASE_URL="https://dashscope.aliyuncs.com/api/v2/apps/protocols/compatible-mode/v1"
export LLM_MODEL_MAIN="qwen3.5-plus"
export LLM_MODEL_FAST="qwen3.5-flash"
export LLM_MODEL_CODE="qwen3-coder-plus"
```

生效：

```bash
source ~/.zshrc
```

验证：

```bash
echo $DASHSCOPE_API_KEY
echo $DASHSCOPE_CHAT_BASE_URL
echo $DASHSCOPE_RESPONSES_BASE_URL
```

### 3.3 用 curl 做第一次连通性验证
```bash
curl -X POST "$DASHSCOPE_CHAT_BASE_URL/chat/completions" \
  -H "Authorization: Bearer $DASHSCOPE_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "qwen3.5-plus",
    "messages": [
      {"role": "system", "content": "You are a helpful assistant."},
      {"role": "user", "content": "只回复：dashscope ok"}
    ]
  }'
```

如果返回正常 JSON，说明 API Key、地域和 Base URL 基本正确。

仓库里也提供了测试脚本：

```bash
./scripts/test-dashscope.sh
```

## 4. 准备项目级环境变量
在项目根目录创建本地环境文件。

建议从 `.env.example` 复制：

```bash
cp .env.example .env
```

或者直接使用仓库里已生成的 `.env`，它已经带了本地开发用的数据库、Redis 和 MinIO 凭据。
你只需要把 `DASHSCOPE_API_KEY` 改成自己的真实值。

当前项目建议至少准备：
- `DASHSCOPE_API_KEY`
- `DASHSCOPE_CHAT_BASE_URL`
- `DASHSCOPE_RESPONSES_BASE_URL`
- `LLM_MODEL_MAIN`
- `LLM_MODEL_FAST`
- `LLM_MODEL_CODE`
- `MYSQL_*`
- `REDIS_*`
- `MILVUS_*`

## 5. 规划仓库结构
在真正写业务前，建议把仓库整理到目标结构：

```text
.
├── AGENTS.md
├── docs/
├── skills/
├── docker-compose.yml
├── .env.example
├── java-service/
└── python-service/
```

当前仓库还是单根 Maven 工程，后续最好尽快拆成 `java-service` 和 `python-service`，否则会越写越乱。

## 6. 准备本地基础设施
本项目必须准备：

- MySQL 8
- Redis 7
- Milvus 2.4

如果用 Docker Compose，本地还通常需要：
- `etcd`
- `minio`

### 6.1 先确认 Docker 能工作
```bash
docker ps
docker network ls
```

仓库里也提供了基础设施启动脚本：

```bash
./scripts/start-infra.sh
./scripts/stop-infra.sh
```

### 6.2 端口占用检查
```bash
lsof -i :3306
lsof -i :6379
lsof -i :19530
lsof -i :8080
lsof -i :8001
```

如果端口已被占用，先处理冲突，再写 compose。

## 7. 准备 Python 模型环境
### 7.1 创建虚拟环境
等 `python-service/` 建出来后执行：

```bash
cd python-service
python3.11 -m venv .venv
source .venv/bin/activate
python --version
```

### 7.2 安装首批依赖
最少会用到：

```bash
pip install fastapi uvicorn pydantic httpx pytest pymilvus sentence-transformers torch rank-bm25 pdfplumber jieba
```

如果你后面决定换 PDF 解析库，可以再调整。

### 7.3 预下载本地模型
你项目规范要求本地模型：

- `BAAI/bge-m3`
- `BAAI/bge-reranker-v2-m3`

建议先写一个最小验证脚本，确认模型能下载和加载成功，再开始写接口。

验证目标：
- embedding 模型能对一句中文生成向量
- reranker 模型能对两段文本输出排序分数

## 8. 准备 Java 环境
等 `java-service/` 建出来后，再进入 Java 工程目录。

### 8.1 依赖方向先定
第一版建议准备这些能力：

- Spring Boot Web
- Validation
- Data JPA
- Data Redis
- Lombok
- MySQL Driver
- Testcontainers
- LangChain4j Spring Boot Starter
- DashScope 或 OpenAI-compatible 的 LangChain4j 模型接入

### 8.2 先验证 Maven 能拉依赖
```bash
cd java-service
mvn -version
mvn -q -DskipTests package
```

第一版只要能编译，不用急着把业务写满。

## 9. 数据库和缓存准备
### 9.1 MySQL
你至少要准备一个库：

```sql
CREATE DATABASE nexus_deepresearch CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

### 9.2 Redis
验证：

```bash
redis-cli -h 127.0.0.1 -p 6379 ping
```

期望返回：

```text
PONG
```

### 9.3 Milvus
验证方式取决于你最终 compose 配置。
最低要求是：
- 19530 可连通
- collection 能创建
- 向量能插入
- 可以按 `COSINE` 搜索

## 10. 先定义第一批固定配置
不要一边开发一边改这些基础值。

建议第一版直接固定：
- Java 服务端口：`8080`
- Python 服务端口：`8001`
- SSE 超时：`5分钟`
- 线程池：核心 `10`，最大 `50`，队列 `100`
- 研究任务限流：每用户每分钟 `5` 次
- Embedding 模型：`BAAI/bge-m3`
- Reranker 模型：`BAAI/bge-reranker-v2-m3`

## 11. 先做 4 个冒烟测试
进入业务开发前，必须先通过这 4 个 smoke test：

### 11.1 百炼 API 冒烟测试
目标：
- `curl` 能返回模型结果

### 11.2 Python 模型冒烟测试
目标：
- `bge-m3` 能加载
- `bge-reranker-v2-m3` 能加载

### 11.3 Milvus 冒烟测试
目标：
- 能建 collection
- 能插入一条向量
- 能查回一条结果

### 11.4 Java AI 冒烟测试
目标：
- Spring Boot 能启动
- 能发一个最小请求到百炼
- 能输出日志

## 12. 再进入正式开发
推荐顺序：

1. 先做目录重构
2. 先写 `docker-compose.yml`
3. 再写 Java 健康检查和任务创建
4. 再写 Python PDF 解析和 embedding
5. 再接 Milvus 和 BM25
6. 再接 LangChain4j + 百炼
7. 最后做 Orchestrator、SSE、限流、报告生成

## 13. 现阶段不要犯的错
- 不要先写 Agent Prompt 再补基础设施
- 不要把 Python 服务写成第二个业务后端
- 不要还没验证本地模型就开始做完整 RAG
- 不要还没确定地域就直接把阿里云 Key 写进代码
- 不要混用多套 LLM 接入方式

## 14. 你下一步最应该做什么
如果你现在马上开工，顺序应该是：

1. 配好 `DASHSCOPE_API_KEY`
2. 跑通一条 `curl` 到百炼
3. 创建 `.env`
4. 把仓库拆成 `java-service/` 和 `python-service/`
5. 再写 `docker-compose.yml`
