# V3：AI Shopping Agent

V3 在已经完成的 V1/V2 商城后端上接入 Spring AI。Agent 继续运行在当前 Spring Boot 模块化单体内，通过受控的 Java 方法调用现有业务服务；本阶段不拆微服务，也不允许模型直接访问数据库。

## 子版本

| 版本 | 目标 | 主要产物 |
| --- | --- | --- |
| V3-0 | 模型接入与基础对话 | Spring AI、模型配置、JWT 聊天接口、异常隔离、基础测试 |
| V3-1 | 只读业务工具 | 商品搜索、详情、SKU、库存 Tool Calling |
| V3-2 | 用户与订单工具 | 本人订单查询、创建订单、写操作确认 |
| V3-3 | 会话与安全 | 多轮记忆、用户隔离、提示注入防护、权限边界 |
| V3-4 | 交互与知识增强 | SSE 流式输出、可观测性、按需要加入 RAG |
| V3-5 | Agent 质量验收 | 评测集、幻觉、越权、异常、降级、回归与发布 |

## V3-0 完成标准

- Maven 版本进入 `3.0.0-SNAPSHOT`，稳定发布标签仍为 `v2.0.0`。
- 使用与 Spring Boot 3.5 兼容的 Spring AI 1.1.x 依赖线。
- `POST /api/v1/agent/chat` 接收自然语言消息并返回统一 `ApiResponse`。
- Agent 接口必须携带有效 JWT；未认证请求返回 `401 UNAUTHORIZED`。
- 请求消息不能为空且最长 2000 个字符。
- 模型提供方、API Key、Base URL、模型名和温度均通过环境变量配置，密钥不进入 Git。
- 默认关闭 Agent 和所有未使用的 AI 模型，未配置密钥时商城后端仍可正常启动和测试。
- Agent 未启用时返回 `503 AGENT_NOT_CONFIGURED`；模型不存在时返回 `503 AGENT_MODEL_UNAVAILABLE`；提供方调用失败时返回不泄露内部信息的 `502 AGENT_MODEL_ERROR`。
- 系统提示明确声明 V3-0 没有业务工具，不能虚构实时商品、库存、订单或支付查询结果。
- Java 测试覆盖 JWT、请求校验、禁用状态、正常模型调用、模型不可用和提供方异常映射。

V3-0 是无状态的基础聊天，不包含 Tool Calling、Chat Memory、SSE 或 RAG，也不会修改数据库。Docker 中的 MySQL、Redis 和 RabbitMQ 继续服务于 V1/V2 业务；本版本不增加新的容器。
