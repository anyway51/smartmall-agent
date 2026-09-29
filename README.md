# SmartMall-QA

SmartMall-QA 是一个面向测试开发学习与面试展示的 API-first 电商项目。

项目由三部分组成：

- `smartmall-backend`：Java + Spring Boot 商城后端。
- `smartmall-agent`：后续使用 Spring AI 构建的智能购物助手。
- `smartmall-test`：Python + pytest 自动化测试工程。

当前处于 **V1：基础商城与基础自动化测试** 阶段。V1 先构建模块化单体，不提前拆分微服务，也不加入 Redis、RabbitMQ 和 Agent。

当前进度：**V1-3 用户、库存和订单已完成**。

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
- 15 个 JUnit/Spring Boot 自动化测试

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

## 版本路线

项目的后续阶段见 [docs/roadmap.md](docs/roadmap.md)。

## 当前环境基线

- Java 17
- Maven 3.9+
- Python 3.13
- Docker Desktop + Docker Compose
- MySQL 使用 Docker 容器，不依赖本机数据库

> 本机已有 MySQL 5.7 占用默认端口，因此项目容器计划映射到 `localhost:3307`，避免影响已有数据和服务。
