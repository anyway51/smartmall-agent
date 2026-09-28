# smartmall-backend

SmartMall-QA 的 Java/Spring Boot 后端。

## 当前内容

- Spring Boot 应用入口
- `GET /api/v1/system/ping`：第一个业务侧探活接口
- `GET /actuator/health`：Spring Boot Actuator 健康检查
- JUnit 单元测试
- Spring Boot 上下文集成测试

## 构建和测试

项目生成 Maven Wrapper 后，在此目录执行：

```powershell
.\mvnw.cmd test
```

## 启动

```powershell
.\mvnw.cmd spring-boot:run
```

启动后访问：

```text
http://localhost:8080/api/v1/system/ping
http://localhost:8080/actuator/health
```

