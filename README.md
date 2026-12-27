# my-agent-platform · 自主智能体开发与管理平台

基于 **Spring Boot 3.5 + WebFlux + Spring AI** 从零构建的响应式自主智能体平台，覆盖「流式对话 → 工具调用 → RAG 知识库检索增强 → 记忆管理 → ReAct 自主规划 → DAG 工作流 → MCP 外部工具接入」完整链路，并附带简洁统一的 Web 控制台。

> 本项目为学习与实践复现作品，代码结构清晰、模块可独立阅读，适合作为 AI Agent 工程化落地的学习样例。

---

## 核心能力

| 模块 | 说明 |
| --- | --- |
| **多模型统一接入** | 策略模式 `ChatModelProvider` + `AiModelFactory`，按数据库 `ai_model` 动态创建并缓存 DeepSeek / DashScope 模型实例 |
| **SSE 流式对话** | `Flux<ServerSentEvent<String>>` 全链路响应式，15 秒心跳保活，`boundedElastic` 隔离阻塞调用，统一 SSE 帧协议 |
| **多轮会话记忆** | Redis 短期记忆缓存（`chat:history:<id>`，1 小时 TTL）+ MySQL 持久化双层存储：命中缓存直接拼 Prompt，未命中回源并回填，Redis 不可用时自动降级；按 `maxContexts` 截取，流式完成后按 `replyId` 落 assistant 消息 |
| **三轨工具合流** | `@Tool` Java 工具 + `SKILL.md` 动态技能 + MCP 外部工具，统一转换为 `ToolCallback[]` 注入 `ChatOptions` |
| **RAG 知识库（完整版）** | 原件存 MinIO → Apache Tika 解析 PDF/DOCX/TXT → 按段落切片 → Ollama `bge-m3` 本地向量化 → Qdrant 按知识库 payload 过滤检索 → 语义+词法混合重排 → Top-K 参考资料注入 Prompt，回答附带引用编号；面向 `VectorStore` 与 S3 抽象编程，可平滑迁移 |
| **技能热加载** | 2 秒指纹扫描 `skills/` 目录，新增或修改 Markdown 技能无需重启服务即可生效 |
| **ReAct 自主规划** | Planner → ReAct → Reflector → Summarizer 四阶段，带最大迭代、单步重试、事实压缩三道护栏 |
| **DAG 工作流引擎** | 节点 / 边 / 执行 / 检查点持久化，SpEL 条件路由、人工审批挂起、`maxSteps` 熔断、Checkpoint 回溯 |
| **MCP 客户端** | 支持 Stdio / SSE / Streamable HTTP 三种传输，连接池与握手工具发现，`SyncMcpToolCallbackProvider` 自动转换 |
| **JWT 鉴权与令牌黑名单** | `system_users` BCrypt 校验签发 12 小时 JWT，WebFlux 过滤器统一拦截 `/api/**`，登出将 token 写入 Redis 黑名单（TTL 为令牌剩余有效期）立即失效；前端 axios 拦截器透明注入 Bearer token，EventSource 兼容 `?token=` |
| **Vue3 管理后台** | 独立 `agent-web` 工程（Vue 3 + TypeScript + Vite + Element Plus），覆盖仪表盘、SSE 对话、模型/工具/技能、ReAct、DAG 工作流、MCP、RAG 知识库全部页面；构建产物由 Spring Boot 单端口托管，History 路由刷新自动转发 `/index.html`，旧静态页归档在 `/legacy/` |

---

## 技术栈

| 层次 | 技术 |
| --- | --- |
| 后端 | Java 21、Spring Boot 3.5.15、Spring WebFlux、Reactor |
| AI | Spring AI 1.1.7、Spring AI Alibaba 1.1.2.0、ToolCallingManager |
| 数据与工具 | MyBatis-Plus、MySQL 8、Redis 7（短期记忆 + JWT 黑名单）、MinIO（S3 对象存储）、Apache Tika、MCP SDK、Hutool JWT/BCrypt、Jackson |
| 向量检索 | Ollama（`bge-m3` 1024 维）、Spring AI `VectorStore` / Qdrant（HNSW + Cosine） |
| 前端 | Vue 3.5、TypeScript、Vite 8、Element Plus、Vue Router、Axios、marked、EventSource (SSE) |

---

## 系统架构

```mermaid
flowchart LR
    UI[Vue3 + Element Plus<br/>agent-web] --> API[Spring WebFlux Controller]

    API --> FACTORY[AiModelFactory<br/>多模型策略工厂]
    API --> CHAT[ChatServiceImpl<br/>SSE + 心跳 + 记忆]
    API --> REACT[AutonomousReActExecutor<br/>四阶段自主规划]
    API --> GRAPH[AiGraphEngine<br/>DAG 状态机]

    CHAT --> TOOLS[ToolCallback 合流]
    REACT --> TOOLS
    TOOLS --> T1[@Tool Java 工具]
    TOOLS --> T2[SKILL.md 动态技能]
    TOOLS --> T3[MCP Client 外部工具]

    CHAT --> RAG[RagServiceImpl<br/>切片 + 相似度检索]
    RAG --> MINIO[MinIO<br/>原始文件]
    RAG --> TIKA[Apache Tika<br/>PDF/DOCX 解析]
    RAG --> VS[VectorStore<br/>Qdrant]
    VS --> EMB[Ollama bge-m3]
    RAG --> DB

    FACTORY --> DS[DeepSeek / DashScope]
    CHAT --> DB[(MySQL my_agent)]
    GRAPH --> DB
    REACT --> DB
```

---

## 快速开始

### 1. 环境要求

- JDK 21
- Maven 3.9+
- Node.js 20+（仅二次开发前端时需要；构建产物已内置在 `static/`）
- MySQL 8.0+
- Python 3.10+（仅用于示例 MCP Server）
- Ollama（用于 RAG 向量化，执行 `ollama pull bge-m3`，默认 `localhost:11434`）
- Docker Desktop（Qdrant + MinIO + Redis，执行 `cd infra && docker compose up -d`）

> 国内网络直连 Docker Hub 超时时，可先通过华为云 SWR 同步仓库拉取 MinIO 再打回标准标签（详见 `infra/docker-compose.yml` 注释）。

### 2. 初始化数据库

```bash
mysql -u root -p < init.sql
```

默认创建数据库 `my_agent` 及 16 张表，并写入初始模型、角色、工具与图模板数据。`init.sql` 可重复执行（无 `DROP TABLE`，使用 `ON DUPLICATE KEY UPDATE`）。

### 3. 配置模型密钥

密钥**不进入代码仓库**，从用户主目录加载：`${user.home}/.my-agent/keys.yaml`

```yaml
spring:
  ai:
    dashscope:
      api-key: sk-你的通义千问密钥
    deepseek:
      api-key: sk-你的DeepSeek密钥

my-agent:
  api-keys:
    dashscope: sk-你的通义千问密钥
    deepseek: sk-你的DeepSeek密钥
```

数据库密码默认 `123456`，可通过环境变量 `MYSQL_PASSWORD` 覆盖，例如：

```bash
export MYSQL_PASSWORD=your_password
```

`application.yaml` 中的 `my-agent.skills-dir` 指向本地技能目录，请改为你的实际路径。

### 4. 启动应用

```bash
cd agent-admin
mvn spring-boot:run
```

或用 IDEA 打开 `agent-admin/pom.xml` → 添加为 Maven 项目 → 运行 `MyAgentApplication`。

启动后访问：

- Vue3 管理后台：<http://localhost:8081/>（默认 `admin / 123456`）
- 旧版静态页：<http://localhost:8081/legacy/index.html>
- 健康检查：<http://localhost:8081/api/health>

> `init.sql` 预置了 4 个模型：`1/2` 为通义千问，`3` 为 DeepSeek-V3，`4` 为 DeepSeek-R1。调用接口时 `modelId=3` 可直接体验 DeepSeek。

### 5. 前端二次开发（可选）

```bash
cd agent-web
npm install
npm run dev       # 开发服务器 http://localhost:9000，/api 自动代理到 8081
npm run build     # 构建产物在 agent-web/dist
```

将 `agent-web/dist/` 内容复制到 `agent-admin/src/main/resources/static/` 即可随 jar 一起发布；后端 `SpaWebFilter` 会把无扩展名的前端路由自动转发到 `/index.html`。

---

## 目录结构

```text
.
├── init.sql                          # 数据库建表与初始数据
├── infra/
│   └── docker-compose.yml            # Qdrant + MinIO + Redis 基础设施（命名卷持久化）
├── agent-web/                        # Vue3 + Element Plus 管理后台
│   ├── package.json / vite.config.ts
│   └── src/
│       ├── api/ / utils/             # axios JWT 拦截器、SSE 封装
│       ├── layout/ / router/         # 侧边栏布局与路由守卫
│       └── views/                    # dashboard / chat / models / tools / skills / react / graph / mcp / knowledge / login
├── skills/                           # Markdown 动态技能（热加载）
│   ├── datetime_provider.md
│   ├── discount_calculator.md
│   ├── litigation_fee_calculator.md
│   └── sop_concise_answer.md
├── mcp-server/                       # 独立 Python MCP Server 示例
│   └── text_tools_mcp_server.py
└── agent-admin/                      # Spring Boot 主工程
    └── src/main/
        ├── java/com/example/myagent/
        │   ├── controller/           # REST / SSE 入口
        │   ├── service/              # 对话、会话、技能注册、RAG 知识库
        │   ├── core/
        │   │   ├── provider/         # 多模型策略实现
        │   │   ├── plan/             # ReAct 四阶段执行器
        │   │   ├── graph/            # DAG 工作流引擎
        │   │   └── mcp/              # MCP 客户端管理
        │   ├── skill/                # 技能解析与动态 ToolCallback
        │   ├── tool/                 # @Tool Java 工具
        │   ├── domain/ / mapper/     # 16 个实体与 MyBatis-Plus Mapper
        │   └── util/                 # ReactiveStreamUtils 心跳保活
        └── resources/
            ├── application.yaml
            └── static/               # Vue3 构建产物（index.html + assets/），legacy/ 为旧版静态页
```

---

## API 速览

| 路径 | 说明 |
| --- | --- |
| `GET /api/health` | 服务健康检查 |
| `GET /api/models` | 模型列表 |
| `POST /api/chat` | 同步对话（阻塞隔离） |
| `GET /api/chat/stream?modelId=3&message=...&knowledgeId=1` | SSE 流式对话（含心跳，指定 `knowledgeId` 时启用 RAG 并推送 `rag` 引用帧） |
| `GET/POST /api/rag/knowledge`、`GET /api/rag/documents` | 知识库与文档列表 |
| `POST /api/rag/documents` | 粘贴正文切片入库并生成向量 |
| `POST /api/rag/documents/upload`（multipart：`knowledgeId` + `file`） | 上传 PDF/DOCX/TXT 等真实文件：原件存 MinIO、Tika 解析、切片入库 |
| `GET /api/rag/documents/{id}/download` | 从 MinIO 下载文档原件 |
| `GET /api/rag/storage/status` | 对象存储与向量库状态 |
| `GET /api/rag/search?knowledgeId=1&query=...` | Top-K 相似度召回测试 |
| `GET /api/rag/embedding-test`、`POST /api/rag/rebuild` | Embedding 自检与向量索引重建 |
| `POST /api/auth/login`、`POST /api/auth/logout`、`GET /api/auth/get-info` | 登录签发 JWT、登出写 Redis 黑名单、当前用户 |
| `GET/POST/DELETE /api/conversations` | 会话管理 |
| `GET /api/conversations/{id}/messages` | 会话历史消息 |
| `GET /api/tools` | 已注册 Java 工具 |
| `GET /api/skills`、`POST /api/skills/refresh` | 技能列表与手动刷新 |
| `GET /api/react/run`、`GET /api/react/stream?task=...` | ReAct 自主执行 |
| `GET /api/graph/templates`、`POST /api/graph/executions` | 工作流模板与执行 |
| `POST /api/graph/executions/{id}/step` `/run` `/resume` `/rewind` | 单步 / 运行 / 恢复 / 回溯 |
| `GET /api/mcp/servers`、`POST /api/mcp/servers/{id}/test` | MCP 服务管理与握手测试 |
| `GET /api/mcp/tools`、`POST /api/mcp/servers/{id}/call` | MCP 工具发现与调用 |

流式接口统一使用 `event: message` 帧，通过 JSON 中的 `type` 区分 `rag` / `message` / `done` / `error` / `heartbeat`，避免浏览器 `EventSource` 因未监听 `done` 而自动重连。

---

## 扩展工具的三条路径

**1. 新增 Java 工具**：在 `tool/` 下实现 `@Tool` 方法并注册为 Bean，即可被 `ToolCallbackProvider` 自动发现。

**2. 新增 Markdown 技能**：在 `skills/` 目录放入带 YAML Frontmatter 的 `.md` 文件（含 `name`、`description` 与脚本/回答逻辑），最多 2 秒后自动热加载，无需重启。

**3. 接入外部 MCP Server**：在 `ai_mcp_server` 表登记服务类型（Stdio / SSE / Streamable HTTP）与连接参数，通过 `/api/mcp/servers/{id}/test` 握手发现工具后，即可在对话中自动调用。仓库自带的 `mcp-server/text_tools_mcp_server.py` 是一个零依赖 Python 示例，暴露 `mcp_text_stats` 与 `mcp_fx_convert` 两个工具。

---

## 关键实现说明

- **心跳保活**：`ReactiveStreamUtils.attachKeepAlivePing` 用 `publish().shared` 共享主流，叠加 `Flux.interval(15s)` 心跳流，`takeUntilOther` 在主流结束时自动停止心跳。
- **WebFlux 阻塞隔离**：`chatModel.call()`、图引擎执行、MCP 握手等阻塞操作均通过 `Mono.fromCallable/fromSupplier(...).subscribeOn(Schedulers.boundedElastic())` 放到独立线程池，避免阻塞事件循环线程。
- **中文编码**：Windows 下启动 Python MCP 子进程时注入 `PYTHONIOENCODING=utf-8`、`PYTHONUTF8=1`，Python 侧 `sys.stdout.reconfigure(encoding="utf-8")` 且 `json.dumps(ensure_ascii=True)`，避免管道 UTF-8 解码出现乱码。
- **RAG 抽象与可迁移性**：`RagServiceImpl` 只依赖 Spring AI `VectorStore` 与自定义 `FileStorage` / `DocumentParser` 接口。向量库从内存 `SimpleVectorStore` 平滑切到 Qdrant、对象存储从 MinIO 换到 OSS/COS，业务代码零改动；启动时从 MySQL `ai_knowledge_segment` 自动重建索引。
- **WebFlux 文件上传**： multipart 表单字段用 `@RequestPart`、文件用 `FilePart` + `DataBufferUtils.join()` 读取字节（`@RequestParam` 与 `MultipartFile` 在 WebFlux 中对二进制 part 会报 415）；删除文档时同步清理 Qdrant 向量与 MinIO 原件，解析失败则回滚数据库并删除已上传对象。
- **多知识库隔离与混合重排**：`SearchRequest.filter()` 下推 `knowledge_id` 到 Qdrant payload，在向量层面精确隔离，避免跨库候选挤占 Top-K；召回后的 `DocumentReranker` 将语义相似度与词法命中分（数字/英文 1.6 倍权重，中文 2-gram）加权融合，改善金额、编号等精确条件类问题的引用排序。接口化后可直接替换为 Cross-Encoder 模型，`my-agent.rag.rerank.enabled=false` 可关闭做 A/B 对比。
- **Redis 会话短期记忆**：`ChatHistoryCache` 以 `chat:history:<conversationId>` 缓存 JSON 消息列表（TTL 1 小时、最多 `maxContexts*2` 条），`saveMessage` 同步追加、`deleteConversation` 同步淘汰；Redis 抛 `DataAccessException` 时自动降级直读 MySQL，保证缓存故障不影响对话。
- **JWT 鉴权**：`JwtAuthWebFilter` 拦截 `/api/**`（放开 `/api/health`、`/api/auth/login`、`/api/auth/status` 与静态页），校验签名、有效期和 Redis `blacklist:<token>` 后注入 `user-id`；`auth.js` 包装全局 `fetch` 自动附带 `Authorization`，包装 `EventSource` 自动追加 `?token=` 解决原生 SSE 无法自定义请求头的问题；密钥用 `JWT_SECRET` 环境变量注入。
- **安全边界**：API 密钥通过 `spring.config.import` 从主目录外部文件加载；数据库密码由环境变量注入；`.gitignore` 已排除构建产物、IDE 配置与本地临时文件。

---

## License

仅供学习与个人项目使用。
