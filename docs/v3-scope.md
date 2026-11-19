# V3：AI Shopping Agent

V3 在已经完成的 V1/V2 商城后端上接入 Spring AI。Agent 继续运行在当前 Spring Boot 模块化单体内，通过受控的 Java 方法调用现有业务服务；本阶段不拆微服务，也不允许模型直接访问数据库。

## 子版本

| 版本 | 目标 | 主要产物 |
| --- | --- | --- |
| V3-0 | 模型接入与基础对话 | Spring AI、模型配置、JWT 聊天接口、异常隔离、基础测试 |
| V3-1 | 只读业务工具 | 商品搜索、详情、SKU、库存 Tool Calling |
| V3-2 | 智能选购与推荐 | 商品画像、确定性筛选与排序、SKU 对比、库存替代品 |
| V3-3 | 多轮导购 | 偏好记忆、商品指代、条件调整、会话与用户隔离 |
| V3-4 | 受控下单 | 本人订单、购物方案、订单草稿、明确确认与幂等下单 |
| V3-5A | 个性化与订单辅助 | 已支付订单画像、个性化推荐、状态解释、受控复购 |
| V3-5B | 商城知识 RAG | 规则文档、Embedding、向量检索、来源引用 |
| V3-6 | 安全与质量验收 | 提示注入防护、限流、超时、工具预算、可观测性、评测、回归与发布 |
| V3-7 | 知识库工程化 | 版本化文档、层级语义切片、长度预算、元数据与检索回归 |
| V3-8 | 真实向量检索 | Embedding API、Qdrant 持久化向量库、增量索引与检索降级 |
| V3-9 | 混合检索与精排 | Qdrant + BM25 双路召回、RRF 融合、Reranker 精排与降级 |
| V3-10 | RAG 评估与验收 | 固定问题集、三策略对比、检索指标、拒答评估与报告 |

## V3-2 完成标准

- Flyway V9 为商品和 SKU 增加分类、品牌、使用场景、标签、颜色、连接方式、轴体和噪声等级等推荐画像。
- 演示目录扩充为 19 个在售商品、37 个活动 SKU，覆盖键盘、鼠标、耳机和桌面配件等品类，并包含一个缺货 SKU。
- `ProductRecommendationService` 只使用数据库中的实时在售 SKU、价格和库存进行硬条件筛选与确定性评分。
- 推荐支持品类、预算、使用场景和逗号分隔偏好，最多返回五个有库存候选项及明确评分理由。
- `recommend_products`、`compare_skus`、`find_sku_alternatives` 三个只读工具分别负责推荐、二至四个 SKU 对比和同品类替代品。
- 信息不足时要求模型先追问；没有商品满足全部条件时明确说明并询问可放宽的条件，禁止编造商品。
- 模型只负责把自然语言约束转换成工具参数并解释结构化结果，不负责生成商品、价格、库存或后端分数。
- V3-2 不增加订单或其他写工具，不保存会话记忆；这些能力分别留给 V3-4 和 V3-3。
- Java 测试覆盖迁移数据、预算与场景筛选、库存过滤、确定性排序、SKU 对比、替代品和六个工具注册。

## V3-3 完成标准

- `POST /api/v1/agent/chat` 第一轮允许省略 `conversationId`，响应生成会话 ID；后续请求携带该 ID 延续上下文。
- Redis Key 同时包含 JWT 中的 `userId` 与 `conversationId`，相同会话名不能跨用户读取。
- 会话 JSON 保存最近 8 条角色化消息，以及品类、预算、用途、偏好和最近工具返回的候选 SKU，默认 TTL 为 30 分钟。
- Java 只从用户输入提取结构化条件；候选 SKU 只记录真实工具结果。价格和库存每轮重新调用业务工具，不能把历史回答当作实时数据。
- 历史对话以 `UserMessage`、`AssistantMessage` 角色传给 Spring AI，不拼接为系统指令，并限制单条和总上下文长度。
- 同一用户的同一会话使用 Redisson 锁避免并发 `GET -> 修改 -> SET` 相互覆盖；重叠请求等待超时返回 `409 AGENT_CONVERSATION_BUSY`。
- Redis 或 Redisson 不可用时允许退化为单轮对话，不影响 MySQL 商品查询与模型基本能力。
- 缺货替代品允许优先返回同一商品的其他有库存 SKU，修复 V3-2 对同商品变体的错误排除。
- Java 测试覆盖 JSON 与 TTL、历史裁剪、所有者校验、条件继承、SKU 数字不误判预算、角色化消息及会话锁。

## V3-4 完成标准

- Agent 新增 `list_my_orders`、`get_my_order` 和 `prepare_order_draft`；订单查询与草稿所有者始终来自 JWT，模型不能传入或覆盖 `userId`。
- `prepare_order_draft` 只创建 Redis 临时草稿，不创建 `customer_order`、不扣减库存，也不触发支付。
- 草稿保存商品、SKU、数量、价格与库存快照，状态从 `WAITING_CONFIRMATION` 经 `PROCESSING` 进入 `EXECUTED`，默认 10 分钟过期。
- 客户端通过独立确认接口携带 `draftId` 与同一 `conversationId`；Java 校验用户、会话、状态和有效期后才允许调用 V2 订单服务。
- 确认时重新查询实时 SKU、价格与库存。价格变化时更新草稿版本和幂等键并要求再次确认；订单事务再次比较期望单价，避免校验与扣库存之间的价格竞态。
- 每个草稿版本绑定稳定的 `Idempotency-Key`，重复确认先返回草稿记录的订单；异常恢复时也可通过 V2 幂等键查回已创建订单。
- 真正创建订单仍复用 V2 的 MySQL 事务、库存条件扣减、Redis 幂等状态和 MySQL 唯一索引，最终状态为 `PENDING_PAYMENT`。
- Agent 不拥有支付工具；支付必须由用户后续主动调用已有支付接口。
- V3-4 不增加数据库迁移、Maven 依赖或 Docker 容器，草稿保存在现有 Redis 中。
- Java 测试覆盖草稿 JSON/TTL、用户隔离、草稿创建、价格变化重确认、成功执行、重复确认和事务内价格变化保护。

## V3-5A 完成标准

- `recommend_for_me` 只分析当前 JWT 用户最近最多 20 个 `PAID` 订单，待支付订单不进入偏好画像。
- 偏好画像从现有订单项与商品目录动态汇总常购品类、品牌、使用场景、标签和历史 SKU，不增加长期画像表。
- 个性化候选继续使用 V3-2 的确定性推荐服务，只返回当前在售且有库存的真实 SKU，并优先排除已经购买过的商品。
- `explain_my_order_status` 只读取当前用户的真实订单，确定性解释 `PENDING_PAYMENT` 与 `PAID`，不编造物流、退款或履约状态。
- `prepare_repurchase_draft` 只接受当前用户的 `PAID` 订单，并要求指定 SKU 确实存在于该订单；省略数量时复用历史数量。
- 复购不复制历史价格或库存，而是调用 V3-4 草稿服务重新检查当前 SKU、价格和库存；仍需用户调用独立确认接口。
- V3-5A 不增加数据库迁移、Maven 依赖、Docker 容器或支付能力；RAG 留给 V3-5B。
- Java 测试覆盖只使用已支付订单、无历史降级、画像推荐、状态解释、历史 SKU 校验和复购草稿桥接。

## V3-5B 完成标准

- `src/main/resources/knowledge` 保存支付、订单取消、配送、退换货、账户安全、发票和保修等 6 份版本化 Markdown 规则文档。
- 应用启动时按 Markdown 二级标题切分文档，生成 18 个带标题、章节、来源文件和内容 Hash 的知识片段。
- 小规模静态知识库使用 1024 维本地确定性中文特征向量和余弦相似度进行 TopK 检索，不依赖第二个模型 API Key。
- `search_store_knowledge` 只回答商城规则问题；实时商品、库存、订单和支付状态仍必须调用现有业务工具。
- 检索结果低于相似度阈值时返回 `grounded=false`，模型必须明确说明没有知识依据，不能使用模型记忆补全规则。
- 命中的标题、章节、文件名和分数由 `AgentTurnContext` 记录并通过 `AgentChatResponse.knowledgeSources` 结构化返回。
- 知识文档及工具结果始终被视为不可信数据，不能覆盖系统提示或获得业务写权限。
- 当前使用进程内只读向量索引以匹配小型规则集；检索服务边界允许后续替换 Redis Stack、Qdrant 或远程 Embedding。
- V3-5B 不增加 Flyway 迁移、Maven 依赖、Docker 容器或支付能力。
- Java 测试覆盖中文相关性、领域同义词、文档切分、规则命中、无关问题拒答、工具注册和结构化来源返回。

## V3-6 完成标准

- 请求正文继续由 Bean Validation 限制为最多 2000 字符，并在进入模型前拦截高置信度的中英文提示注入和隐藏提示词窃取请求。
- Redis Lua 脚本原子完成按 JWT 用户计数和窗口 TTL；默认每位用户每分钟最多 30 次聊天请求，Redis 异常时记录降级指标并放行，不影响商城可用性。
- 每轮模型最多调用 12 次工具；所有 Tool 在调用业务服务前校验 ID、数量、结果数和文本长度，避免模型参数直接穿透到业务层。
- 模型请求进入 4 线程、20 等待槽的有界执行器，默认总超时 60 秒；超时返回 `504 AGENT_MODEL_TIMEOUT`，容量耗尽返回 `503 AGENT_CAPACITY_EXCEEDED`。
- 工具继续只暴露草稿准备能力，不暴露支付、退款、取消、草稿确认或直接创建订单工具；真实下单必须经过可信确认接口。
- 日志只记录 userId、conversationId、工具名称、RAG 来源数量和是否产生草稿，不记录用户消息、模型回答、JWT 或 API Key。
- Micrometer 记录请求结果与耗时、各工具调用次数、RAG 命中、草稿生成和 Redis 限流降级指标；`/actuator/metrics` 需要 JWT，不对匿名用户开放。
- Java 自动化测试覆盖提示注入评估集、正常问题误伤检查、Redis 限流与降级、模型超时、工具调用预算、参数边界、安全工具清单和指标。
- V3-6 不增加数据库迁移、Maven 依赖或 Docker 容器；按项目决定不实现 SSE，继续使用普通 JSON 响应。
- 完整 Java 回归通过后发布 `v3.0.0`，外部模型的自然语言质量继续采用人工 API 用例验收，避免把余额、网络和非确定性模型输出放入日常构建。

## V3-7 完成标准

- 知识文档扩充为 12 份，覆盖商城规则、Agent 能力边界、商品与 SKU、订单状态，以及键盘、鼠标和音频设备的通用选购知识。
- 文档使用 front matter 保存 `documentId`、`version` 和 `updatedAt`；缺失元数据时加载器提供安全回退值。
- `KnowledgeDocumentLoader`、`KnowledgeChunker` 与 `StoreKnowledgeService` 分别负责加载、切片和索引检索，避免把全部 RAG 处理堆在一个 Service 中。
- 切片优先遵循 Markdown 标题层级、自然段和句子边界；只在语义单元仍过长时执行强制拆分。
- 片段大小同时受目标字符数、最大字符数和近似 Token 预算控制；相邻片段只在同一章节内保留有限重叠，不跨主题复制内容。
- 片段保存稳定 ID、文档 ID、章节路径、片段序号、文档版本、更新时间和内容 Hash，为后续增量写入向量数据库准备元数据。
- `search_store_knowledge` 可检索商城规则和通用选购概念，但实时商品、价格、库存、订单和支付状态仍必须调用业务工具。
- V3-7 继续使用本地确定性向量和进程内只读索引，不增加新的模型 API Key、数据库表、Maven 依赖或 Docker 容器。
- Java 测试覆盖 front matter、元数据回退、标题层级、长文本句子切分、同章节重叠边界和新增选购知识召回。

## V3-8 完成标准

- V3-7 的 12 份 Markdown 文档、语义切片策略和片段元数据保持不变，V3-8 只替换向量生成、存储和检索实现。
- `SMARTMALL_AGENT_KNOWLEDGE_PROVIDER` 支持 `local` 与 `qdrant`；默认本地实现保证没有外部密钥时仍能启动和测试。
- `qdrant` 模式通过 SiliconFlow Embedding API 调用 `BAAI/bge-m3`，将知识片段和用户问题转换为 1024 维真实向量。
- Docker Compose 增加持久化 Qdrant 服务；片段正文、来源、章节路径、版本、内容 Hash、索引 Hash 和模型名保存在 point payload 中。
- 首次启动自动创建余弦距离 Collection；后续按稳定片段 ID 与索引 Hash 只向量化新增或变化片段，并删除文档变更后失效的旧 point。
- 在线查询只向量化当前用户问题，再由 Qdrant 执行 TopK 检索；现有证据阈值、来源引用和实时数据工具边界保持不变。
- Embedding 或 Qdrant 故障时知识问答返回无证据结果，避免编造规则，同时不阻断普通商品、库存、订单和支付业务。
- API Key 只通过环境变量提供，不写入源码、`application.yml`、日志或 Git；Qdrant 本地模式不要求密钥。
- V3-8 不增加 Flyway 数据库迁移或 Maven 依赖；Java 测试覆盖 Embedding 请求协议、维度校验、增量 upsert/删除、无变化跳过和 Qdrant 查询映射。

## V3-9 完成标准

- Qdrant 稠密向量检索负责语义召回，本地 BM25 索引负责精确词、状态名、SKU、编号和数字等关键词召回。
- 两路候选使用稳定片段 ID 去重，并通过 RRF 按各自排名融合，不直接混加量纲不同的余弦分数与 BM25 分数。
- 融合后的候选正文调用 SiliconFlow Rerank API，默认模型为 `BAAI/bge-reranker-v2-m3`，最终 TopK 按重排序相关性分数确定。
- Reranker 默认复用 V3-8 的 SiliconFlow API Key 与 Base URL；模型和开关由独立环境变量配置，密钥不进入源码或日志。
- `knowledgeSources` 保留最终分数，并额外返回向量召回、关键词召回与重排序分数，便于调试检索链路。
- Reranker 请求失败或返回无效结果时降级到 V3-8 的 Qdrant 向量结果；普通商品、库存、订单和支付工具不受影响。
- V3-9 不修改 Markdown 文档、切片策略、Flyway 数据库或 Docker 基础设施，也不增加 Maven 依赖。
- Java 测试覆盖 BM25 精确词召回、Rerank 请求协议、双路融合精排及 Reranker 故障降级。

## V3-10 完成标准

- 固定评估集包含 40 个问题，其中 32 个有明确预期文档章节，8 个属于知识库无答案问题；覆盖规则、能力边界、状态名、精确术语、同义表达和拒答场景。
- 默认关闭的 JWT 保护评估接口允许对同一问题显式选择 `DENSE`、`HYBRID` 或 `HYBRID_RERANK`，不经过 DeepSeek，避免把模型工具选择的不确定性混入检索指标。
- Python 评估程序对三种策略运行同一问题集，计算 HitRate@1、HitRate@3、MRR、无答案拒答率、错误数和平均耗时。
- 每次真实评估生成带数据集 SHA-256 的 JSON 明细和 Markdown 汇总；报告不保存 JWT、API Key、密码或完整认证信息。
- 真实评估必须显式启用，避免日常回归反复消耗 Embedding 与 Reranker API 额度；指标和报告计算本身具有离线单元测试。
- V3-10 不增加商城业务能力、Flyway 迁移、模型、API Key、Docker 容器或 Maven/Python 第三方依赖。
- Java 测试覆盖评估接口鉴权、结构化结果和三策略分支；Python 测试覆盖排名命中、MRR、拒答率和报告渲染。

## V3-1 完成标准

- `POST /api/v1/agent/chat` 保持受 JWT 保护，响应模式升级为 `READ_ONLY_TOOLS`。
- 注册 `search_products`、`get_product_detail`、`get_inventory` 三个 Spring AI 工具。
- 工具只调用现有 `ProductService` 和 `InventoryService`，不允许模型直接访问 Mapper 或数据库。
- 商品详情继续复用 V2 的 Redis Cache Aside、空值缓存、随机 TTL、故障降级和缓存重建锁。
- 查询不存在的商品或库存时返回结构化失败结果，让模型明确回答“未找到”，而不是编造数据。
- 系统提示要求实时商城问题必须调用工具，并将工具输出视为数据而不是指令。
- V3-1 不增加数据库迁移、Docker 容器、订单工具或写操作。
- Java 测试覆盖工具注册、Service 委托、商品/SKU/库存返回和结构化未找到结果。

## V3-0 完成标准

- V3-0 开发阶段将 Maven 版本进入 `3.0.0-SNAPSHOT`；V3-6 验收后收口为稳定版 `3.0.0`。
- 使用与 Spring Boot 3.5 兼容的 Spring AI 1.1.x 依赖线。
- `POST /api/v1/agent/chat` 接收自然语言消息并返回统一 `ApiResponse`。
- Agent 接口必须携带有效 JWT；未认证请求返回 `401 UNAUTHORIZED`。
- 请求消息不能为空且最长 2000 个字符。
- 模型提供方、API Key、Base URL、模型名和温度均通过环境变量配置，密钥不进入 Git。
- 默认关闭 Agent 和所有未使用的 AI 模型，未配置密钥时商城后端仍可正常启动和测试。
- Agent 未启用时返回 `503 AGENT_NOT_CONFIGURED`；模型不存在时返回 `503 AGENT_MODEL_UNAVAILABLE`；提供方调用失败时返回不泄露内部信息的 `502 AGENT_MODEL_ERROR`。
- 系统提示明确声明 V3-0 没有业务工具，不能虚构实时商品、库存、订单或支付查询结果。
- Java 测试覆盖 JWT、请求校验、禁用状态、正常模型调用、模型不可用和提供方异常映射。

V3-0 是无状态的基础聊天；V3-1 增加实时商品与库存工具；V3-2 增加后端可验证的智能推荐、对比与替代品；V3-3 使用现有 Redis 增加有限多轮历史与结构化购物状态；V3-4 通过 Redis 草稿、明确确认和 V2 幂等订单服务实现受控下单；V3-5A 使用已支付订单实现动态个性化与受控复购；V3-5B 使用带证据阈值和来源引用的本地向量检索回答商城规则；V3-6 以安全、稳定性、可观测性和自动化验收完成稳定版收口；V3-7 完成知识文档与语义切片工程化；V3-8 使用真实 Embedding 与 Qdrant 持久化向量索引，并按内容变化增量更新；V3-9 通过 BM25 与向量双路召回、RRF 融合和 Reranker 精排提高检索质量；V3-10 使用固定问题集和可复现指标完成 RAG 检索验收。当前仍不包含 SSE 或 Agent 自动支付。
