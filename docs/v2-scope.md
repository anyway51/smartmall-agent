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
