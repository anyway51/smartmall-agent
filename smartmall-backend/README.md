# smartmall-backend

SmartMall-QA 的 Java/Spring Boot 后端。当前稳定版本为 `v1.0.0`，当前开发版本为 `2.0.0-SNAPSHOT`，已完成 V2-0 基础设施准备。

## 当前技术栈

- Java 17、Spring Boot 3.5
- Maven
- MySQL、Flyway
- Redis、RabbitMQ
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
- `POST /api/v1/orders`：创建订单并扣减库存
- `GET /api/v1/orders`：查询本人订单
- `GET /api/v1/orders/{orderId}`：查询本人订单详情

在 Swagger 中先调用注册或登录接口，复制响应中的 `accessToken`，再点击页面右上角 `Authorize`，粘贴 Token（不需要手工添加 `Bearer `），即可调用带锁图标的用户和订单接口。

订单价格从数据库读取，客户端不能指定价格。库存使用带条件的 SQL 原子扣减；任意 SKU 库存不足时，整个数据库事务回滚，不留下订单，也不会错误扣减其他 SKU。

## 执行测试

```powershell
.\mvnw.cmd test
```

测试使用 H2 内存数据库的 MySQL 兼容模式。Flyway 会自动执行与本地 MySQL 相同的迁移脚本，因此测试不会修改 Docker MySQL 或本机已有数据库。当前共有 17 个测试，包含 JUnit 单元测试、Mockito 服务层测试和 Spring Boot 集成测试，覆盖商品、注册登录、鉴权、订单权限、库存扣减和事务回滚。

真实 HTTP 接口、Docker MySQL、Redis 和 RabbitMQ 的端到端验证位于同级的 `smartmall-test` 工程。V2-0 增加了基础设施健康、Redis 往返和 RabbitMQ 临时队列收发测试。

## 停止本地基础设施

```powershell
docker compose stop
```

`stop` 只停止容器并保留数据。不要随意执行 `docker compose down --volumes`，因为它会删除项目持久化卷。
