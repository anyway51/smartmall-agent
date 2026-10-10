# V2：Redis、消息与一致性

V2 在 V1 模块化单体和自动化测试基线之上，引入 Redis 与 RabbitMQ，重点练习缓存、幂等、并发、异步消息和最终一致性。V2 不为了“技术多”而立即拆微服务；先在可测试的单体中把核心机制实现正确。

## 子版本

| 版本 | 目标 | 主要产物 |
| --- | --- | --- |
| V2-0 | 基础设施准备 | Redis、RabbitMQ、Spring 配置、健康检查、Python 连通性测试 |
| V2-1 | 商品缓存 | Cache Aside、TTL、缓存更新与失效、缓存穿透保护 |
| V2-2 | 幂等与并发控制 | 下单幂等键、Redis 原子操作/分布式锁、锁粒度与异常释放 |
| V2-3 | 支付与消息链路 | 模拟支付、RabbitMQ 支付成功事件、订单状态流转 |
| V2-4 | 消息可靠性 | Publisher Confirm、持久化、手动 ACK、重试、死信队列、消费幂等 |
| V2-5 | 最终一致性 | 本地消息表/Outbox、补偿扫描、异常恢复与一致性验证 |
| V2-6 | 并发与故障验收 | 并发自动化、Redis/MQ 故障、恢复验证、V2 回归与发布 |

## V2-0 完成标准

- Docker Compose 同时管理 MySQL、Redis 和 RabbitMQ。
- 三个容器都有健康检查和独立持久化卷。
- Spring Boot 能连接三项基础设施，Actuator 能展示依赖健康状态。
- Java 测试仍使用 H2，且不依赖 Docker 中的 Redis 或 RabbitMQ。
- Python 测试启动前检查 MySQL、Redis、RabbitMQ 和后端。
- Python 具备 Redis 写入/读取/清理和 RabbitMQ 临时队列收发测试。
- V1 的业务接口和自动化回归测试继续通过。

V2-0 只建立“可连接、可观察、可测试”的基础设施，不在这一版实现商品缓存、分布式锁、支付消息或最终一致性。

## V2-1 完成标准

- 商品详情采用 Cache Aside：缓存未命中时读取 MySQL 并回填 Redis。
- 正常商品缓存使用基础 TTL 加随机抖动，降低大量 key 同时过期的风险。
- 不存在的商品使用短 TTL 空值缓存，阻止重复无效请求穿透到 MySQL。
- Redis 读写异常时降级到 MySQL，缓存不会成为商品查询的唯一数据来源。
- Java 单元测试证明缓存命中不查询 Mapper、未命中回填缓存、负缓存不查询 Mapper。
- Python 自动化测试验证真实 Redis key、TTL、缓存命中、过期重建和空值缓存。
- 商品写接口尚未加入；未来写入 MySQL 后应删除对应商品详情缓存。

V2-1 不实现热点 key 重建锁、订单幂等、并发库存或 RabbitMQ 业务消息；这些分别进入 V2-2 及后续版本。

## V2-2 完成标准

- 创建订单要求 `Idempotency-Key`，同一次重试复用 Key 并返回原订单。
- 请求内容使用 SHA-256 摘要与幂等键绑定；同 Key 不同内容返回 `IDEMPOTENCY_KEY_REUSED`。
- Redis 使用 `SET NX` 和短期 `PROCESSING`、长期 `COMPLETED` 状态协调重复请求。
- 幂等状态成功转换和失败释放使用 Lua 比较当前持有者后原子更新/删除。
- `customer_order` 保存 `idempotency_key` 与 `request_hash`，并以 `(user_id, idempotency_key)` 唯一索引作为最终防重保障。
- Redis 暂时不可用时，订单仍可依靠数据库唯一约束保证最终只创建一条。
- 商品详情冷缓存重建使用 Redisson `RLock`，锁内进行第二次缓存检查；锁不可用时有界降级到 MySQL。
- 库存继续使用 MySQL 条件 `UPDATE` 和事务回滚作为最终防超卖机制。
- Java 测试覆盖请求摘要、Redis 幂等决策、Redisson 获取/释放锁、锁内二次检查和接口语义。
- Python 测试覆盖顺序重试、并发同 Key、同 Key 不同内容、20 路抢 5 件库存和并发冷缓存请求。

V2-2 不引入支付或 RabbitMQ 业务消息；支付状态和消息生产进入 V2-3。

## V2-3 完成标准

- Flyway V6 新增 `payment` 表；当前模拟模型中一张订单只有一条成功支付记录。
- `POST /api/v1/orders/{orderId}/payments` 只允许订单所属用户调用，支付金额从订单真实金额读取。
- 支付记录以独立数据库事务提交，提交成功后才发布 `PaymentSuccessEvent`。
- RabbitMQ 使用持久化 Direct Exchange、Queue 和 `payment.success` routing key 连接生产者与消费者。
- 消费者校验事件与支付记录，并以条件更新将订单从 `PENDING_PAYMENT` 改为 `PAID`。
- 订单状态改变时写入 `order_status_log`；订单已经是 `PAID` 时再次处理不会重复写日志。
- 同一订单重复调用支付接口返回原支付记录，不创建第二条支付，也不再次发布消息。
- Java 集成测试使用 Mock RabbitTemplate 隔离外部 RabbitMQ，并直接驱动消费者验证状态变更。
- Python 端到端测试经过真实 HTTP、MySQL 和 RabbitMQ，使用有界轮询等待订单最终变为 `PAID`。

V2-3 暂不承诺消息的完整可靠投递：Publisher Confirm、手动 ACK、重试、死信队列和正式的事件消费幂等进入 V2-4；支付事务成功但消息尚未发出时进程崩溃的缺口由 V2-5 Outbox 解决。

## V2-4 完成标准

- RabbitMQ 使用 correlated Publisher Confirm；Broker NACK、确认超时都视为发布失败。
- 开启 mandatory Return，不可路由消息即使收到 Broker ACK 也视为失败。
- Exchange、主队列、DLQ 和消息均持久化；主队列通过 DLX 与 DLQ 连接。
- Consumer 使用手动 ACK，只有业务事务成功或确认事件已消费后才确认消息。
- 业务失败后携带 `x-smartmall-retry-attempt` 重新发布，默认最多处理三次。
- 重发消息无法得到发布确认时 NACK 并重新入队原消息，避免在重试交接时丢失。
- 达到最大处理次数后拒绝且不重新入队，由 RabbitMQ 写入 DLQ 并生成 `x-death` 元数据。
- Flyway V7 新增 `consumed_message`，以 `event_id` 主键实现消费幂等。
- 消费记录、订单状态更新和状态日志位于同一数据库事务；失败时整体回滚。
- Java 测试覆盖 ACK/NACK/Return、手动 ACK、重发、重发失败、最终拒绝和重复消费。
- Python 测试通过真实 RabbitMQ 验证失败事件三次处理后进入 DLQ，并检查 retry 与 `x-death` 头。

V2-4 解决的是“消息已经尝试发送以后”的可靠性。支付事务提交成功、但进程在首次发布前崩溃的问题仍需 V2-5 Outbox 解决。

## V2-5 完成标准

- Flyway V8 新增 `outbox_event` 本地消息表，保存事件 ID、JSON 载荷、状态、重试次数、下次重试时间和处理租约。
- `payment` 与 `PAYMENT_SUCCESS` Outbox 事件在同一个 MySQL 事务中写入；任意一步失败都会整体回滚。
- 支付 HTTP 请求不再直接依赖 RabbitMQ：事务成功即返回，RabbitMQ 暂时不可用时事件仍保存在数据库。
- 后台调度器批量扫描 `PENDING` 事件，先以条件更新领取处理权，再发布到 RabbitMQ。
- 只有 Publisher Confirm 成功后才把 Outbox 状态改为 `SENT`；发布失败恢复为 `PENDING` 并按指数退避重试。
- 达到配置的最大投递次数后状态改为 `FAILED`，并保留最后一次错误供人工排查。
- `PROCESSING` 处理租约超时后可被其他实例重新领取，覆盖进程在发送前崩溃的恢复场景。
- 若进程在 RabbitMQ 已确认、但 `SENT` 尚未落库时崩溃，事件会以相同 `event_id` 再发；V2-4 的 `consumed_message` 负责消费去重。
- Java 测试覆盖事务写入、成功发送、发送失败、指数退避、最大次数和过期租约恢复。
- 真实 API 验收覆盖 RabbitMQ 正常链路，以及 RabbitMQ 停止时支付成功、恢复后自动补发并最终将订单改为 `PAID`。

V2-5 建立的是“至少一次投递 + 消费幂等”的最终一致性方案，不宣称消息只会发送一次。

## V2-6 完成标准

- Java 新增 Outbox 事务原子性集成测试：Outbox 写入失败时支付记录整体回滚，订单保持待支付。
- Python 日常回归覆盖 46 个真实 HTTP、MySQL、Redis 和 RabbitMQ 场景。
- 保留 20 路同键幂等、20 路抢 5 件库存、20 路冷缓存重建等并发验收。
- 故障测试默认跳过，只有设置 `SMARTMALL_RUN_FAULT_TESTS=true` 才会停止 Docker 容器。
- Redis 停止时，商品详情从 MySQL 降级返回；Redis 恢复后商品接口重新可用。
- RabbitMQ 停止时，模拟支付和 Outbox 事件仍在同一事务中成功落库，订单暂时保持 `PENDING_PAYMENT`。
- RabbitMQ 恢复后，调度器自动补发原事件，Outbox 变为 `SENT`，消费者将订单最终更新为 `PAID`。
- 故障测试无论成功或失败都会尝试重新启动被停止的容器；验收结束后三个容器均恢复健康。
- Maven/OpenAPI 版本统一为 `2.0.0`，形成 V2 验收报告并创建 Git 标签 `v2.0.0`。

V2-6 完成后，V2 的缓存、幂等、并发、异步消息、可靠投递和最终一致性链路正式收口。后续新增能力进入 V3，不再继续扩大 V2 范围。
