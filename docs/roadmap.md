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

- V3-0：Spring AI、模型配置和受 JWT 保护的基础对话
- V3-1：商品、SKU 与库存只读 Tool Calling
- V3-2：智能选购、确定性推荐、SKU 对比与替代品
- V3-3：多轮导购、偏好记忆、会话与用户隔离
- V3-4：订单查询、购物方案、订单草稿与确认后下单
- V3-5A：已支付订单个性化、状态解释与受控复购
- V3-5B：商城规则文档、Embedding、向量检索与来源引用
- V3-6：安全、SSE、可观测性、评测、回归与发布

## V4：商城业务增强

- 购物车与收货地址
- 订单取消、超时关单和库存释放
- 管理员权限和商品后台管理
- 可选的优惠券、退款和物流状态
- 将新增业务能力按安全边界注册为 Agent 工具

## V5：完整质量工程

- Allure 报告
- Docker Compose 完整环境
- CI 自动构建与回归
- 性能测试
- 故障测试
- 日志、指标和问题定位

## V6：可选微服务化

- 根据真实边界拆分少量服务
- Gateway、服务调用和注册发现
- 跨服务超时、重试、故障隔离与一致性测试
