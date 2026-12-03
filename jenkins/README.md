# SmartMall Jenkins 流水线

仓库中的三个 Jenkinsfile 采用 Pipeline as Code。Jenkins 任务均选择 `Pipeline script from SCM`，仓库为当前 GitHub 仓库，分支为 `*/main`。

| Jenkins 任务 | Script Path | 用途 |
| --- | --- | --- |
| `smartmall-ci-fast` | `jenkins/Jenkinsfile.ci-fast` | Java 160 项测试、Python 9 项离线测试、JaCoCo、JAR |
| `smartmall-api-regression` | `jenkins/Jenkinsfile.api-regression` | 46 项常规接口与基础设施回归、JUnit XML、HTML 报告 |
| `smartmall-ai-evaluation` | `jenkins/Jenkinsfile.ai-evaluation` | 90 题 RAG 检索与 30 个 Agent 行为场景评测 |

## Jenkins Credentials

在 `Manage Jenkins -> Credentials -> System -> Global credentials` 中创建以下 `Secret file`。上传本地文件时，Jenkins 只保存密文凭据；文件内容不得提交到 Git。

| Credential ID | 文件来源 | 用途 |
| --- | --- | --- |
| `smartmall-backend-ci-env` | 以 `smartmall-backend/.env.example` 为模板的接口 CI 环境文件 | Docker 依赖与普通后端 |
| `smartmall-test-ci-env` | 以 `smartmall-test/.env.example` 为模板的测试环境文件 | pytest 与 AI 评测访问后端和依赖 |
| `smartmall-ai-backend-env` | AI、评测、Qdrant、Embedding、Reranker 均启用的后端环境文件 | AI 评测后端及外部 API Key |

AI 环境文件至少应启用：

```properties
SMARTMALL_AGENT_ENABLED=true
SMARTMALL_AGENT_EVALUATION_ENABLED=true
SMARTMALL_AGENT_KNOWLEDGE_PROVIDER=qdrant
SMARTMALL_AGENT_KNOWLEDGE_TOP_K=3
SMARTMALL_RERANK_ENABLED=true
SMARTMALL_AGENT_REQUESTS_PER_WINDOW=200
```

并填写真实的 Chat、Embedding、Reranker API Key。Jenkins 控制台不会主动打印环境文件内容。

## 运行边界

- 接口回归默认使用 `-m "not fault"`，不会执行会停止 Redis/RabbitMQ 的故障恢复测试。
- 两个需要后端的任务会启动当前提交构建出的 JAR，并在结束后停止该 Java 进程。
- 接口回归后端使用 `18080`，AI 评测后端使用 `18081`，避免占用日常 IDEA 的 `8080`。
- Docker 依赖默认保留运行，避免影响本机共享开发环境；只有勾选 `STOP_DEPENDENCIES_AFTER_RUN` 才执行 `docker compose down`。
- AI 任务必须显式勾选 `CONFIRM_EXTERNAL_API_USAGE`，防止误触发外部 API 费用。
- Jenkins Windows 服务账户必须有权限访问 Docker Desktop，并且能连接 Python 包索引和模型 API。
