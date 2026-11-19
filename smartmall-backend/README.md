# smartmall-backend

SmartMall-QA 的 Java/Spring Boot 后端。当前稳定版本为 `v3.0.0`；V3 已完成智能导购、多轮记忆、受控下单、个性化、商城规则 RAG，以及安全、限流、超时、可观测性和质量验收。

## 当前技术栈

- Java 17、Spring Boot 3.5
- Maven
- MySQL、Flyway
- Redis、Redisson、RabbitMQ、Qdrant
- Spring AI 1.1、OpenAI 兼容 Chat Model
- SiliconFlow Embedding API（默认 `BAAI/bge-m3`）
- SiliconFlow Rerank API（默认 `BAAI/bge-reranker-v2-m3`）
- MyBatis
- Spring Security、BCrypt、JWT
- OpenAPI、Swagger UI
- JUnit 5、Mockito、Spring Boot Test、MockMvc、H2

## 本地配置

仓库只提交 `.env.example`，真实的 `.env` 被 Git 忽略。首次拉取项目后执行：

```powershell
Copy-Item .env.example .env
```

然后把 `.env` 中的本地数据库密码替换为自己的值。
同时把 `SMARTMALL_JWT_SECRET` 设置为至少 32 字节的随机字符串。真实 `.env` 不会提交到 Git。

V3 Agent 默认关闭，因此没有模型 API Key 时，商城后端和原有测试仍可正常运行。要启用 Agent，在 `.env` 或 IDEA 运行配置的环境变量中设置：

```properties
SMARTMALL_AGENT_ENABLED=true
SMARTMALL_AI_MODEL_CHAT=openai
SMARTMALL_AI_API_KEY=你的模型服务密钥
SMARTMALL_AI_BASE_URL=https://api.openai.com
SMARTMALL_AI_CHAT_MODEL=gpt-4o-mini
SMARTMALL_AI_TEMPERATURE=0.2
```

`SMARTMALL_AI_BASE_URL` 和模型名可以替换为所使用的 OpenAI 兼容服务参数。API Key 只写入被 Git 忽略的 `.env`，不要写入 `application.yml` 或提交到仓库。V3-6 的限流、超时和工具预算都有安全默认值，按需在 `.env.example` 对应的 `SMARTMALL_AGENT_*` 环境变量中调整。

V3-8 的真实向量检索需要额外启用 Qdrant provider，并配置 Embedding API：

```properties
SMARTMALL_AGENT_KNOWLEDGE_PROVIDER=qdrant
SMARTMALL_EMBEDDING_API_KEY=你的SiliconFlow密钥
SMARTMALL_EMBEDDING_BASE_URL=https://api.siliconflow.cn/v1
SMARTMALL_EMBEDDING_MODEL=BAAI/bge-m3
SMARTMALL_EMBEDDING_DIMENSIONS=1024
SMARTMALL_QDRANT_BASE_URL=http://localhost:6333
SMARTMALL_QDRANT_COLLECTION=smartmall_knowledge_v1
```

API Key 是平台凭证，不与单个模型绑定；实际调用的模型由 `SMARTMALL_EMBEDDING_MODEL` 指定。未配置这些变量时默认继续使用 V3-7 的本地确定性索引，便于离线开发和自动化测试。

V3-9 在 Qdrant 语义召回之外增加 BM25 关键词召回，并使用 RRF 融合候选结果。启用远程重排序只需再增加：

```properties
SMARTMALL_RERANK_ENABLED=true
SMARTMALL_RERANK_MODEL=BAAI/bge-reranker-v2-m3
```

默认复用现有的 `SMARTMALL_EMBEDDING_API_KEY` 和 `SMARTMALL_EMBEDDING_BASE_URL`，不需要创建第二把 API Key。只有希望为 Reranker 使用独立凭证或地址时，才配置可选的 `SMARTMALL_RERANK_API_KEY` 与 `SMARTMALL_RERANK_BASE_URL`。

V3-10 的检索与 Agent 行为评估接口默认不存在。只在本地评估时显式启用；完整行为测试约有 34 个模型轮次，因此同时提高本地评估账号的每分钟限额：

```properties
SMARTMALL_AGENT_EVALUATION_ENABLED=true
SMARTMALL_AGENT_REQUESTS_PER_WINDOW=200
```

评估接口包括检索对比 `POST /api/v1/agent/evaluations/knowledge-search`、带非敏感工具轨迹的 `POST /api/v1/agent/evaluations/behavior-chat`，以及固定配置快照 `GET /api/v1/agent/evaluations/configuration`。三者都需要 JWT；不会返回 API Key、JWT 或密码。评估完成后应关闭开关并恢复常规限额，这些接口不属于商城业务能力。

## 启动本地基础设施

先启动 Docker Desktop，再在本目录执行：

```powershell
docker compose up -d
docker compose ps
```

项目数据库映射到 `localhost:3307`，不会占用本机 MySQL 5.7 使用的 `3306`。
Redis 映射到 `localhost:6379`；RabbitMQ AMQP 与管理端分别映射到 `localhost:5672` 和 `localhost:15672`；Qdrant HTTP 与 gRPC 分别映射到 `localhost:6333` 和 `localhost:6334`。

Flyway 会在 Spring Boot 第一次连接数据库时自动创建表并写入演示数据，无需手工执行 SQL。

如果从已运行过 V2-3 的 RabbitMQ 数据卷升级，旧的同名主队列没有 DLX 参数。确认队列无待处理消息后执行一次：

```powershell
docker exec smartmall-rabbitmq rabbitmqctl delete_queue -p smartmall smartmall.order.payment-success.queue
```

重新启动后端后，Spring 会用同名重建带 DLX 参数的主队列。全新环境不需要这个步骤。

## 启动后端

```powershell
.\mvnw.cmd spring-boot:run
```

也可以在 IntelliJ IDEA 中运行 `SmartMallApplication`。

## 可访问地址

- 探活接口：`http://localhost:8080/api/v1/system/ping`
- 商品列表：`http://localhost:8080/api/v1/products`
- 商品搜索：`http://localhost:8080/api/v1/products?keyword=keyboard`
- 商品详情：`http://localhost:8080/api/v1/products/1`
- SKU 库存：`http://localhost:8080/api/v1/inventory/skus/1`
- Swagger UI：`http://localhost:8080/swagger-ui.html`
- Actuator：`http://localhost:8080/actuator/health`
- Agent 指标目录：`GET http://localhost:8080/actuator/metrics`（需要 JWT）
- RabbitMQ 管理页：`http://localhost:15672`
- Qdrant：`http://localhost:6333`
- V3 Agent：`POST http://localhost:8080/api/v1/agent/chat`
- Agent 草稿查询：`GET http://localhost:8080/api/v1/agent/order-drafts/{draftId}?conversationId=...`
- Agent 草稿确认：`POST http://localhost:8080/api/v1/agent/order-drafts/{draftId}/confirm`

## 主要交易接口

- `POST /api/v1/auth/register`：注册并返回 JWT
- `POST /api/v1/auth/login`：登录并返回 JWT
- `GET /api/v1/users/me`：查询当前用户
- `GET /api/v1/inventory/skus/{skuId}`：查询库存
- `POST /api/v1/orders`：携带 `Idempotency-Key` 创建订单并扣减库存
- `GET /api/v1/orders`：查询本人订单
- `GET /api/v1/orders/{orderId}`：查询本人订单详情
- `POST /api/v1/orders/{orderId}/payments`：模拟成功支付并发布 RabbitMQ 事件
- `GET /api/v1/orders/{orderId}/payments`：查询本人订单的支付记录

在 Swagger 中先调用注册或登录接口，复制响应中的 `accessToken`，再点击页面右上角 `Authorize`，粘贴 Token（不需要手工添加 `Bearer `），即可调用带锁图标的用户和订单接口。

第一轮聊天可以不传 `conversationId`：

```json
{
  "message": "请介绍一下机械键盘的常见轴体"
}
```

响应会返回 `conversationId`。后续追问将它原样带回：

```json
{
  "message": "便宜一点的呢？",
  "conversationId": "上一轮响应中的 conversationId"
}
```

V3.0.0 的响应 `mode` 为 `SAFE_GROUNDED_ASSISTANT`。Redis 使用 `smartmall:agent:conversation:{userId}:{conversationId}` 保存最多 8 条近期角色化消息、结构化购物条件和真实工具返回的候选 SKU，默认 30 分钟过期。价格和库存不会作为可信记忆复用，每轮仍通过业务工具查询实时数据。相同 `conversationId` 在不同 JWT 用户下对应不同 Redis Key；同一会话的并发请求由 Redisson 锁保护。Redis 不可用时接口降级为单轮对话。

模型可以调用六个商品只读工具、`list_my_orders`、`get_my_order` 和 `prepare_order_draft`。订单工具的用户身份来自 JWT，模型不能指定 `userId`。`prepare_order_draft` 只把实时商品、SKU、价格、库存和数量快照写入 Redis，不会创建订单或扣减库存；响应中的 `orderDraft` 会返回 `draftId` 和 `WAITING_CONFIRMATION` 状态。

V3-5A 继续增加 `recommend_for_me`、`explain_my_order_status` 和 `prepare_repurchase_draft`。个性化画像只分析最近最多 20 个 `PAID` 订单，从真实商品元数据汇总常购品类、品牌、场景和标签，再调用现有确定性推荐服务查询当前在售且有库存的候选项；画像不单独落库。状态解释只使用当前用户的真实订单状态，不编造物流、退款或履约进度。复购必须指定历史订单中的一个 SKU，重新校验当前价格和库存后生成新的 V3-4 草稿，仍需独立确认接口才能创建订单。

V3-5B 新增 `search_store_knowledge`。应用启动时读取 `src/main/resources/knowledge` 下的 6 份 Markdown 规则文档，按二级标题切分为 18 个带标题、章节和文件名元数据的知识片段；使用 1024 维本地确定性中文特征向量和余弦相似度完成 TopK 检索。低于阈值时返回 `grounded=false`，要求模型明确表示没有依据；命中时响应中的 `knowledgeSources` 返回实际使用的文档、章节和分数。当前知识量很小，因此使用进程内只读向量索引，不增加外部 Embedding API、向量数据库或第二把密钥；`StoreKnowledgeService` 保持独立边界，后续可以替换为 Redis Stack、Qdrant 或远程 Embedding 实现。

例如可以询问 `未支付订单会自动取消并释放库存吗？` 或 `Agent 能直接替我付款吗？`。这类规则问题应返回非空 `knowledgeSources`；商品价格、库存和本人订单状态问题则不会使用知识库来源，而会继续调用实时业务工具。

V3-7 将知识库扩充为 12 份规则、能力边界、状态说明和通用选购文档，共生成 40 个语义片段。文档加载、切片和检索已经拆分：加载器读取 `documentId`、`version`、`updatedAt` 等 front matter；切片器优先保留 Markdown 标题层级、自然段和句子边界，再使用字符上限与保守的近似 Token 预算兜底，并只在同一章节的连续片段间保留少量重叠。每个片段保存稳定 ID、章节路径、序号、版本和内容 Hash，为后续接入真实 Embedding 模型与 Qdrant 的增量索引做准备。V3-7 阶段仍使用本地向量与进程内索引，不增加 API Key、数据库表或 Docker 容器。

V3-8 新增可切换的 `qdrant` 知识索引。应用启动时读取 V3-7 生成的片段，调用 SiliconFlow Embedding API 生成 1024 维真实向量并写入 Qdrant；在线检索阶段只对用户问题生成向量，再由 Qdrant 执行 TopK 相似度搜索。稳定片段 ID、索引 Hash 与 Embedding 模型名共同决定是否需要更新：文档未变化时跳过向量化，新增或修改片段执行 upsert，已经删除的片段从 Qdrant 清理。Embedding 或 Qdrant 暂时不可用时，知识问答降级为无证据结果，不影响普通商城业务工具。

V3-9 将在线检索升级为两路召回：Qdrant 负责语义相似的稠密向量候选，本地 BM25 负责状态名、SKU、编号和精确术语候选；两路结果先通过 RRF 按排名融合、去重，再把候选正文交给 `BAAI/bge-reranker-v2-m3` 精排并选出最终 TopK。`knowledgeSources` 同时保留最终分数、向量召回分数、关键词分数和重排序分数，便于解释检索过程。Reranker 暂时不可用时自动降级为 V3-8 的 Qdrant 向量结果，不影响实时业务工具。

V3-10 在 `smartmall-test/rag_evaluation` 提供两套固定配置评估：90 道 RAG 检索题对纯向量、混合检索和混合加精排运行同一批问题，计算 HitRate@3、Recall@3、Precision@3、MRR、无答案空结果率、平均返回片段数、P90/P95 耗时和执行错误数；30 个 Agent 行为场景固定使用混合加精排策略，验证工具选择、必需参数、回答断言、澄清、多轮上下文、跨用户安全和异常处理。两部分分别生成 JSON 明细与 Markdown 报告，不合成为一个总分；日常 Java 和 Python 回归不会自动调用外部模型评估。

V3-6 在调用模型前拦截高置信度的中英文提示注入和隐藏提示词窃取请求，并使用 Redis Lua 对 JWT 用户执行默认每分钟 30 次的聊天限流。模型调用由 4 线程、20 排队槽的有界执行器承载，总等待默认不超过 60 秒；每轮最多调用 12 次工具。所有工具在进入业务服务前校验 ID、数量、结果数和文本长度。限流 Redis 不可用时会放行并记录降级，不会破坏订单、库存和草稿确认的业务安全边界。

Micrometer 暴露 `smartmall.agent.requests`、`smartmall.agent.request.duration`、`smartmall.agent.tool.calls`、`smartmall.agent.rag.grounded`、`smartmall.agent.drafts.prepared` 和 `smartmall.agent.rate_limit.degraded`。指标不使用 userId 或 conversationId 作为标签，也不记录用户消息、模型回答、JWT 或 API Key。除健康检查外，Actuator 指标接口需要有效 JWT。

客户端必须使用响应里的 `draftId` 与同一个 `conversationId` 调用草稿确认接口。Java 会校验草稿所有者、会话、状态和过期时间，并重新查询实时价格与库存。价格变化时返回 `RECONFIRMATION_REQUIRED` 和更新后的草稿，不创建订单；再次确认新价格后才复用 V2 `OrderService` 创建 `PENDING_PAYMENT` 订单。草稿使用固定且带版本的 `Idempotency-Key`，执行成功后记录 `EXECUTED` 与 `orderId`，重复确认只返回同一订单。支付不会被 Agent 自动调用，仍需用户主动使用支付接口。

创建订单必须携带 8～100 位的 `Idempotency-Key` 请求头。一次新的用户操作使用新 Key；网络重试必须复用原 Key。第一次成功创建返回 `201`，相同 Key 和相同请求内容的重试返回原订单与 `200`；同一个 Key 改变请求内容返回 `409 IDEMPOTENCY_KEY_REUSED`。

订单幂等使用 Redis `SET NX` 抢占处理资格，并记录 `PROCESSING/COMPLETED` 状态；请求内容以 SHA-256 摘要绑定幂等键。MySQL 的 `(user_id, idempotency_key)` 唯一索引是 Redis 异常时的最终防线。失败处理使用 Lua 比较持有者后再删除 Redis 状态，避免误删其他请求。

商品详情缓存未命中时使用 Redisson `RLock` 控制热点 Key 重建，并在获得锁后再次检查缓存。锁等待或 Redis 异常时会有界降级到 MySQL。订单价格仍从数据库读取，库存仍使用带条件的 SQL 原子扣减；任意 SKU 库存不足时，整个数据库事务回滚。

模拟支付金额始终读取订单的 `total_amount`，而不是信任客户端。支付记录与 `PAYMENT_SUCCESS` Outbox 事件在同一个 MySQL 事务中写入；后台调度器确认 RabbitMQ 接收事件后，将 Outbox 标记为 `SENT`。消费者从 `smartmall.order.payment-success.queue` 接收事件，将订单从 `PENDING_PAYMENT` 条件更新为 `PAID` 并记录状态日志。相同订单重复支付返回原支付记录，不创建第二条 Outbox 事件。

V2-4 开启 correlated Publisher Confirm 和 mandatory Return；只有 Broker ACK 且消息成功路由才认为发布成功。消息与队列均持久化，消费者处理成功或识别出重复 `eventId` 后才手动 ACK。普通失败会携带递增 attempt 头重新发布，最多处理三次；最终失败通过主队列 DLX 进入 `smartmall.order.payment-success.dlq`。重发本身无法获得确认时，原消息会重新入队。

消费前插入 `consumed_message`，它与订单更新、状态日志处于同一 MySQL 事务；相同 `eventId` 受主键约束拦截并直接 ACK。

V2-5 的 Outbox 调度器默认每 500ms 扫描待发送事件。多实例通过条件更新竞争处理权；发送失败按 2s 起步指数退避，默认最多尝试 10 次。处理实例崩溃后，超过 30s 的 `PROCESSING` 事件可被重新领取。若消息已发出但 `SENT` 状态尚未提交，调度器会使用原 `event_id` 再发，由消费幂等保证订单只产生一次业务效果。

## 执行测试

```powershell
.\mvnw.cmd test
```

测试使用 H2 内存数据库的 MySQL 兼容模式。Flyway 会自动执行与本地 MySQL 相同的迁移脚本，因此测试不会修改 Docker MySQL 或本机已有数据库。当前共有 160 个测试，包含 JUnit 单元测试、Mockito 服务层测试和 Spring Boot 集成测试，覆盖商品缓存、Redisson 锁、幂等状态、请求摘要、注册登录、鉴权、订单权限、库存扣减、事务回滚、消息可靠性、Outbox、Spring AI 调用、推荐与多轮记忆、Agent 草稿状态机、价格并发保护、个性化、受控复购、知识文档切分、Embedding 客户端、Qdrant 增量索引、BM25、RRF、Reranker 降级、评估接口、证据阈值、提示注入、限流降级、模型超时、工具预算和指标。

真实 HTTP 接口、Docker MySQL、Redis 和 RabbitMQ 的端到端验证位于同级的 `smartmall-test` 工程。V2-4 会向真实 RabbitMQ 发送必然失败的测试事件，验证三次处理后进入 DLQ，并清理测试死信。V2-6 另有显式启用的故障组，会临时停止 Redis 和 RabbitMQ，再验证降级与自动恢复。V3 的确定性推荐与会话记忆核心由 Java 测试覆盖，避免把依赖外部模型、余额和自然语言随机性的用例混入日常 Python 回归。

## 停止本地基础设施

```powershell
docker compose stop
```

`stop` 只停止容器并保留数据。不要随意执行 `docker compose down --volumes`，因为它会删除项目持久化卷。
