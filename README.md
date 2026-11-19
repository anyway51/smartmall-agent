# SmartMall Agent

SmartMall Agent 是一个基于 Spring Boot 与 Spring AI 的智能商城后端项目，包含完整的商城交易链路、受控购物 Agent、RAG 知识检索和自动化评测体系。

项目由两套工程组成：

- `smartmall-backend`：Java + Spring Boot 商城后端；V3 的 Spring AI Agent 也在该工程内，与现有业务服务集成。
- `smartmall-test`：Python + pytest 自动化测试工程。

**V1：基础商城与基础自动化测试** 和 **V2：缓存、消息与一致性** 均已完成。项目继续保持模块化单体，不为了堆叠技术提前拆分微服务。

当前稳定版本：**v3.0.0**。

当前阶段：**V3-10 Agent 与 RAG 固定配置评估已完成**。RAG 检索使用 90 道题对比纯向量、混合检索和混合加精排三种策略；Agent 行为使用 30 个场景（约 34 个模型轮次）验证工具选择、参数提取、澄清、多轮上下文、安全边界和异常处理。实时商品、库存和本人订单仍只通过受控业务工具查询，Agent 无权自动支付。

目前已经具备：

- Spring Boot Web 应用与健康检查
- Docker Compose 隔离的 MySQL 数据库
- Flyway 自动建表和初始化演示数据
- MyBatis 商品与 SKU 查询
- BCrypt 密码加密、JWT 登录鉴权
- 库存查询与带库存条件的原子扣减
- 创建订单、查询本人订单和数据权限隔离
- 下单事务与库存不足整体回滚
- 统一 API 响应、参数校验和异常处理
- Swagger UI 接口文档
- 160 个 JUnit、Mockito 和 Spring Boot 自动化测试
- 独立的 Python + pytest 自动化测试工程
- API Client、fixture、参数化、鉴权与数据权限测试
- MySQL 数据断言、事务回滚验证和测试数据清理
- 48 个 pytest 场景：46 个日常回归，加 2 个显式启用的 Docker 故障恢复测试
- Redis 与 RabbitMQ 的本地容器、健康检查和自动化连通性测试
- Redis 商品详情缓存、缓存穿透保护、随机 TTL 和故障降级
- Redisson 热点商品缓存重建锁与锁内二次检查
- `Idempotency-Key` 下单幂等、请求摘要校验和 Redis `PROCESSING/COMPLETED` 状态
- MySQL 幂等唯一索引和条件扣减双重最终保障
- 同键重复下单、20 路并发重试和 20 路抢 5 件库存的自动化验收
- 模拟支付记录、RabbitMQ `payment.success` 事件和订单 `PENDING_PAYMENT -> PAID` 异步流转
- Python 轮询验证异步最终状态、支付金额可信来源和跨用户支付权限
- RabbitMQ 三次有界处理、失败重发、DLQ 路由和 `x-death` 自动化验收
- `consumed_message` 事件去重表与订单状态更新的同一数据库事务
- `payment` 与 `outbox_event` 同事务写入、后台补偿投递和故障恢复
- Redis 停机时商品查询降级到 MySQL、RabbitMQ 恢复后 Outbox 自动补发的发布验收
- Spring AI 1.1、基础购物助手聊天接口和模型故障隔离
- Agent 输入校验、JWT 保护和聊天能力边界提示
- 商品、SKU、价格与库存的只读 Tool Calling
- 商品分类、品牌、场景、标签和 SKU 规格画像，以及 19 个在售演示商品
- 后端确定性推荐评分、预算/场景/偏好筛选、SKU 对比与缺货替代品
- Redis 保存最近对话、预算、品类、用途、偏好和真实工具候选 SKU，30 分钟自动过期
- JWT 用户与 `conversationId` 双重会话隔离、Redisson 会话并发保护和 Redis 故障单轮降级
- Agent 本人订单查询、Redis 短期订单草稿、明确确认与二次价格/库存校验
- 草稿层与 V2 订单层双重幂等，重复确认返回同一订单；支付仍由用户单独发起
- 已支付订单动态偏好画像、实时个性化推荐、可信订单状态解释和指定历史 SKU 复购草稿
- 12 份商城规则与选购文档、40 个语义知识片段、真实 Embedding、Qdrant 向量召回、BM25 关键词召回、RRF 融合、Reranker 精排和来源引用
- 90 道 RAG 固定评估题，支持纯向量、混合检索与混合加精排三种策略对比，统计 HitRate@3、Recall@3、Precision@3、MRR、无答案空结果率、平均返回片段数、P90/P95 耗时和错误数
- 30 个 Agent 行为场景（约 34 个模型轮次），覆盖工具选择、必需参数、回答断言、澄清、多轮上下文、跨用户安全和异常处理
- Markdown 标题层级、自然段和句子优先切片，字符与近似 Token 双重上限、同章节条件重叠及文档版本元数据
- 基于稳定片段 ID、内容 Hash 和 Embedding 模型标识的 Qdrant 增量写入与失效片段清理
- Redis 用户级 Agent 限流、60 秒模型总超时、有界模型执行器和单轮 12 次工具调用预算
- 高置信度提示注入拦截、Tool 参数校验和禁止支付/退款/直接创建订单的工具白名单验收
- Micrometer 请求耗时、结果、工具调用、RAG 命中、草稿生成和限流降级指标
- 160 个 Java 自动化测试（包含 Agent 记忆、草稿状态机、个性化、复购、知识切片、Embedding/Qdrant 索引、混合检索、重排序、评估接口与 V3-6 安全测试）

## V1 目标

完成一条可以运行和测试的最小交易链路：

```text
用户登录 -> 查询商品 -> 检查库存 -> 创建订单 -> 查询订单
```

同时建立：

- Java 单元测试和集成测试
- Python 接口自动化测试
- MySQL 数据断言
- OpenAPI/Swagger 接口文档
- Git 小步提交和版本标签

详细范围和验收标准见 [docs/v1-scope.md](docs/v1-scope.md)。

Python 测试工程的 PyCharm 配置和运行方式见 [smartmall-test/README.md](smartmall-test/README.md)。

V2 的子版本和验收边界见 [docs/v2-scope.md](docs/v2-scope.md)，本地基础设施说明见 [docs/v2-infrastructure.md](docs/v2-infrastructure.md)。

V1 的最终测试结果、完成标准和已知限制见 [docs/v1.0.0-acceptance.md](docs/v1.0.0-acceptance.md)。

V2 的最终测试结果、故障恢复结论和已知限制见 [docs/v2.0.0-acceptance.md](docs/v2.0.0-acceptance.md)。

V3 的子版本和 Agent 能力边界见 [docs/v3-scope.md](docs/v3-scope.md)。

V3 的最终测试边界、运行参数、指标和已知限制见 [docs/v3.0.0-acceptance.md](docs/v3.0.0-acceptance.md)。

## 版本路线

项目的后续阶段见 [docs/roadmap.md](docs/roadmap.md)。

## 当前环境基线

- Java 17
- Maven 3.9+
- Python 3.13
- Docker Desktop + Docker Compose
- MySQL、Redis、RabbitMQ、Qdrant 使用 Docker 容器，不依赖本机服务

> 本机已有 MySQL 5.7 占用默认端口，因此项目容器计划映射到 `localhost:3307`，避免影响已有数据和服务。
