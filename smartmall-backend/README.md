# smartmall-backend

SmartMall-QA 的 Java/Spring Boot 后端。当前完成 V1-2：MySQL 与商品模块。

## 当前技术栈

- Java 17、Spring Boot 3.5
- Maven
- MySQL、Flyway
- MyBatis
- OpenAPI、Swagger UI
- JUnit 5、Spring Boot Test、MockMvc、H2

## 本地配置

仓库只提交 `.env.example`，真实的 `.env` 被 Git 忽略。首次拉取项目后执行：

```powershell
Copy-Item .env.example .env
```

然后把 `.env` 中的本地数据库密码替换为自己的值。

## 启动 MySQL

先启动 Docker Desktop，再在本目录执行：

```powershell
docker compose up -d mysql
docker compose ps
```

项目数据库映射到 `localhost:3307`，不会占用本机 MySQL 5.7 使用的 `3306`。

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
- Swagger UI：`http://localhost:8080/swagger-ui.html`
- Actuator：`http://localhost:8080/actuator/health`

## 执行测试

```powershell
.\mvnw.cmd test
```

测试使用 H2 内存数据库的 MySQL 兼容模式。Flyway 会自动执行与本地 MySQL 相同的迁移脚本，因此测试不会修改 Docker MySQL 或本机已有数据库。

## 停止数据库

```powershell
docker compose stop mysql
```

`stop` 只停止容器并保留数据。不要随意执行 `docker compose down --volumes`，因为它会删除项目数据库卷。
