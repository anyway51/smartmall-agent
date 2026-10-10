# SmartMall pytest 自动化测试

这是 SmartMall-QA 的独立 Python 测试工程。它通过 HTTP 调用 Spring Boot 后端，并直接连接 MySQL、Redis 和 RabbitMQ 验证业务数据与基础设施行为。

当前共有 48 个测试场景：46 个日常回归测试，以及 2 个需要显式开启的 Docker 故障恢复测试。V1 建立基础业务测试，V2 逐步加入基础设施、缓存、幂等、并发、异步支付、消息可靠性、Outbox 和故障恢复，覆盖：

- 健康检查
- 注册、登录、密码哈希和参数校验
- 商品、SKU 和库存查询
- 创建订单、订单列表和订单详情
- JWT 缺失、伪造 Token 和跨用户数据隔离
- 库存不足时订单与库存整体回滚
- HTTP 响应、MySQL 数据和库存日志断言
- 唯一测试数据生成及定向清理
- Actuator 中 MySQL、Redis、RabbitMQ 的健康状态
- Redis 临时 key 写入、读取和清理
- RabbitMQ 自动删除临时队列的消息收发
- 商品详情缓存写入、命中、TTL、过期重建和空值缓存
- 同一幂等键顺序/并发重试只创建一个订单
- 同一幂等键改变请求内容时拒绝处理
- Redis 幂等完成状态和 MySQL 唯一记录校验
- 20 路不同请求抢 5 件库存且不超卖
- 20 路冷缓存并发请求与 Redisson 重建锁验收
- 支付记录和订单金额的 MySQL 断言
- RabbitMQ 支付成功事件驱动订单最终变为 `PAID`
- 重复支付复用原记录，以及跨用户支付/查询隔离
- RabbitMQ 消费失败后递增重试次数并最终进入 DLQ
- 死信 `x-death`、最终 attempt 头和未完成事件不落消费去重表
- 支付与 Outbox 同事务写入、Outbox 状态和消费事件 ID 一致性
- Redis 停止时商品查询降级到 MySQL，恢复后重新提供缓存
- RabbitMQ 停止时支付仍成功落库，恢复后 Outbox 自动补发并最终将订单改为 `PAID`

## 在 PyCharm 中打开

不需要复制文件。直接在 PyCharm 选择 `File -> Open`，打开本目录：

```text
C:\Users\Administrator\Documents\ChatGPT\Test&Dev\smartmall-test
```

项目已经创建好虚拟环境。首次打开后，在 `Settings -> Project -> Python Interpreter` 中选择：

```text
C:\Users\Administrator\Documents\ChatGPT\Test&Dev\smartmall-test\.venv\Scripts\python.exe
```

如果 `.venv` 不存在，可以在项目终端执行：

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
```

## 启动和执行顺序

1. 启动 Docker Desktop，确认 `smartmall-qa` 中的 MySQL、Redis、RabbitMQ 容器正在运行。
2. 在 IDEA 中运行 `SmartMallApplication`，确认 `http://localhost:8080/actuator/health` 返回 `UP`。
3. 在 PyCharm 中右键 `tests` 目录，选择 `Run 'pytest in tests'`。

也可以在 PyCharm Terminal 中执行：

```powershell
.\.venv\Scripts\python.exe -m pytest -v
```

默认运行会跳过 2 个会停止 Docker 容器的故障测试。只运行 46 个日常回归：

```powershell
.\.venv\Scripts\python.exe -m pytest -m "not fault" -v
```

V2 发布验收时单独运行故障组：

```powershell
$env:SMARTMALL_RUN_FAULT_TESTS = "true"
.\.venv\Scripts\python.exe -m pytest tests\test_fault_recovery.py -v
```

故障组要求 Docker Desktop 和后端已经启动。测试会临时停止 `smartmall-redis`、`smartmall-rabbitmq`，并在 `finally` 中重新启动；不要在共享或生产环境运行。

按类别执行：

```powershell
.\.venv\Scripts\python.exe -m pytest -m security -v
.\.venv\Scripts\python.exe -m pytest -m transaction -v
.\.venv\Scripts\python.exe -m pytest -m db -v
.\.venv\Scripts\python.exe -m pytest -m infrastructure -v
.\.venv\Scripts\python.exe -m pytest -m cache -v
.\.venv\Scripts\python.exe -m pytest -m idempotency -v
.\.venv\Scripts\python.exe -m pytest -m concurrency -v
.\.venv\Scripts\python.exe -m pytest -m payment -v
.\.venv\Scripts\python.exe -m pytest -m messaging -v
.\.venv\Scripts\python.exe -m pytest -m fault -v
```

## 工程结构

```text
smartmall-test/
├── clients/       # API Client，对 requests 的业务封装
├── config/        # 环境变量和测试配置
├── tests/         # pytest 测试用例
├── utils/         # 断言、数据工厂和数据库工具
├── conftest.py    # fixture 与环境检查
├── pytest.ini     # pytest 规则和 marker
└── requirements.txt
```

本地配置保存在 `.env`，Git 只跟踪不含密码的 `.env.example`。测试用户使用唯一名称；测试结束后只删除本轮创建的数据，并恢复被用例修改过的库存，不会清空整张业务表。
