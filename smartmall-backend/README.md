# smartmall-backend

SmartMall-QA 的 Java/Spring Boot 后端。当前稳定版本为 `v1.0.0`，当前开发版本为 `2.0.0-SNAPSHOT`，已完成 V2-3 支付与 RabbitMQ 基础消息链路。

## 当前技术栈

- Java 17、Spring Boot 3.5
- Maven
- MySQL、Flyway
- Redis、Redisson、RabbitMQ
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

## 启动本地基础设施

先启动 Docker Desktop，再在本目录执行：

```powershell
docker compose up -d
docker compose ps
```

项目数据库映射到 `localhost:3307`，不会占用本机 MySQL 5.7 使用的 `3306`。
Redis 映射到 `localhost:6379`；RabbitMQ AMQP 与管理端分别映射到 `localhost:5672` 和 `localhost:15672`。

Flyway 会在 Spring Boot 第一次连接数据库时自动创建表并写入演示数据，无需手工执行 SQL。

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
- RabbitMQ 管理页：`http://localhost:15672`

## V1 交易接口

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

创建订单必须携带 8～100 位的 `Idempotency-Key` 请求头。一次新的用户操作使用新 Key；网络重试必须复用原 Key。第一次成功创建返回 `201`，相同 Key 和相同请求内容的重试返回原订单与 `200`；同一个 Key 改变请求内容返回 `409 IDEMPOTENCY_KEY_REUSED`。

订单幂等使用 Redis `SET NX` 抢占处理资格，并记录 `PROCESSING/COMPLETED` 状态；请求内容以 SHA-256 摘要绑定幂等键。MySQL 的 `(user_id, idempotency_key)` 唯一索引是 Redis 异常时的最终防线。失败处理使用 Lua 比较持有者后再删除 Redis 状态，避免误删其他请求。

商品详情缓存未命中时使用 Redisson `RLock` 控制热点 Key 重建，并在获得锁后再次检查缓存。锁等待或 Redis 异常时会有界降级到 MySQL。订单价格仍从数据库读取，库存仍使用带条件的 SQL 原子扣减；任意 SKU 库存不足时，整个数据库事务回滚。

模拟支付金额始终读取订单的 `total_amount`，而不是信任客户端。支付事务提交后，生产者向 `smartmall.payment.exchange` 发布 `payment.success` 事件；消费者从 `smartmall.order.payment-success.queue` 接收事件，将订单从 `PENDING_PAYMENT` 条件更新为 `PAID` 并记录状态日志。相同订单重复支付返回原支付记录，不重复发消息。

V2-3 只完成基础异步业务链路。Publisher Confirm、手动 ACK、重试、死信队列、严格的事件消费幂等进入 V2-4；支付落库后进程崩溃导致消息未发出的事务缺口由 V2-5 Outbox 解决。

## 执行测试

```powershell
.\mvnw.cmd test
```

测试使用 H2 内存数据库的 MySQL 兼容模式。Flyway 会自动执行与本地 MySQL 相同的迁移脚本，因此测试不会修改 Docker MySQL 或本机已有数据库。当前共有 42 个测试，包含 JUnit 单元测试、Mockito 服务层测试和 Spring Boot 集成测试，覆盖商品缓存、Redisson 锁、幂等状态、请求摘要、注册登录、鉴权、订单权限、库存扣减、事务回滚以及支付消息生产与消费。

真实 HTTP 接口、Docker MySQL、Redis 和 RabbitMQ 的端到端验证位于同级的 `smartmall-test` 工程。V2-3 测试会真实创建支付记录，并轮询等待 RabbitMQ 消费者把订单更新为 `PAID`。

## 停止本地基础设施

```powershell
docker compose stop
```

`stop` 只停止容器并保留数据。不要随意执行 `docker compose down --volumes`，因为它会删除项目持久化卷。
