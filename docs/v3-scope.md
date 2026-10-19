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
| V3-5 | 个性化与售后 | 历史偏好、关联推荐、订单辅助、按需要加入 RAG |
| V3-6 | 安全与质量验收 | 提示注入防护、SSE、可观测性、评测、回归与发布 |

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

- Maven 版本进入 `3.0.0-SNAPSHOT`，稳定发布标签仍为 `v2.0.0`。
- 使用与 Spring Boot 3.5 兼容的 Spring AI 1.1.x 依赖线。
- `POST /api/v1/agent/chat` 接收自然语言消息并返回统一 `ApiResponse`。
- Agent 接口必须携带有效 JWT；未认证请求返回 `401 UNAUTHORIZED`。
- 请求消息不能为空且最长 2000 个字符。
- 模型提供方、API Key、Base URL、模型名和温度均通过环境变量配置，密钥不进入 Git。
- 默认关闭 Agent 和所有未使用的 AI 模型，未配置密钥时商城后端仍可正常启动和测试。
- Agent 未启用时返回 `503 AGENT_NOT_CONFIGURED`；模型不存在时返回 `503 AGENT_MODEL_UNAVAILABLE`；提供方调用失败时返回不泄露内部信息的 `502 AGENT_MODEL_ERROR`。
- 系统提示明确声明 V3-0 没有业务工具，不能虚构实时商品、库存、订单或支付查询结果。
- Java 测试覆盖 JWT、请求校验、禁用状态、正常模型调用、模型不可用和提供方异常映射。

V3-0 是无状态的基础聊天；V3-1 增加实时商品与库存工具；V3-2 增加后端可验证的智能推荐、对比与替代品；V3-3 使用现有 Redis 增加有限多轮历史与结构化购物状态；V3-4 通过 Redis 草稿、明确确认和 V2 幂等订单服务实现受控下单。当前仍不包含 SSE、RAG 或 Agent 自动支付，也不增加新的 Docker 容器。
