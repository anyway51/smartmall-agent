# V2 本地基础设施

## 服务与端口

| 服务 | 容器 | 本机端口 | 用途 |
| --- | --- | --- | --- |
| MySQL 8.4 | `smartmall-mysql` | `3307` | 业务持久化数据 |
| Redis 7.4 | `smartmall-redis` | `6379` | 后续缓存、幂等键和分布式协调 |
| RabbitMQ 4.1 | `smartmall-rabbitmq` | `5672` | 后续业务事件传递 |
| RabbitMQ Management | `smartmall-rabbitmq` | `15672` | 队列、交换机和消息状态观察 |

所有端口、用户名和密码都从未提交的 `.env` 读取。示例键位于 `smartmall-backend/.env.example`。

## 启停命令

在 `smartmall-backend` 目录执行：

```powershell
docker compose up -d
docker compose ps
```

停止但保留数据：

```powershell
docker compose stop
```

不要随意执行 `docker compose down --volumes`，因为它会删除数据库、Redis 和 RabbitMQ 的持久化卷。

## 管理入口

- 后端健康详情：`http://localhost:8080/actuator/health`
- RabbitMQ 管理页：`http://localhost:15672`

RabbitMQ 管理页使用 `.env` 中的 `SMARTMALL_RABBITMQ_USERNAME` 和 `SMARTMALL_RABBITMQ_PASSWORD` 登录。

## 命名约定

后续 Redis key 使用：

```text
smartmall:{业务域}:{用途}:{标识}
```

例如后续商品缓存可以使用 `smartmall:product:detail:1`。测试临时 key 固定以 `smartmall:test:` 开头并在用例结束后删除。

RabbitMQ 的业务交换机、队列、重试和死信命名会在 V2-3/V2-4 随真实支付事件一起落地。V2-0 只用自动删除的临时队列验证连接和消息收发，不留下假的业务拓扑。
