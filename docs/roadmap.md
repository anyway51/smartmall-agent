# 项目路线

## V1：基础商城与基础自动化（已完成，v1.0.0）

- Spring Boot 模块化单体
- MySQL
- 用户、商品、库存、订单
- JUnit、Mockito、Spring Boot Test
- Python、requests、pytest

## V2：缓存、消息与一致性（已完成，v2.0.0）

- Docker Compose 中的 Redis、RabbitMQ 与基础设施验收
- Redis 商品缓存
- 防重复提交与并发库存
- RabbitMQ 支付事件
- 消息幂等、重试和最终一致性
- Redis、MQ 和并发自动化测试
- Redis、RabbitMQ 停机与恢复验收

## V3：AI Shopping Agent

- Spring AI
- Tool Calling
- 商品自然语言搜索与比较
- 购物车操作和本人订单查询
- 多轮对话、权限和写操作确认
- Agent 幻觉、越权、异常和降级测试

## V4：完整质量工程

- Allure 报告
- Docker Compose 完整环境
- CI 自动构建与回归
- 性能测试
- 故障测试
- 日志、指标和问题定位

## V5：可选微服务化

- 根据真实边界拆分少量服务
- Gateway、服务调用和注册发现
- 跨服务超时、重试、故障隔离与一致性测试
