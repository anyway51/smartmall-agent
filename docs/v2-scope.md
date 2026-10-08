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
