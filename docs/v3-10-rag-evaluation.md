# V3-10 Agent 与 RAG 固定配置评估

V3-10 不增加商城业务功能，而是评价现有 RAG 检索与 Agent 行为。评估接口默认关闭、受 JWT 保护；评估报告不保存 API Key、JWT 或密码。

## 两个评估模块

### RAG 检索评估

- 90 题：40 道单证据、25 道多证据、10 道抽象/口语化鲁棒性题和 15 道无答案题。
- 75 道有答案题、15 道无答案题。
- 同一套题分别执行 `DENSE`、`HYBRID` 和 `HYBRID_RERANK`。
- 多证据标注采用“组间必须同时满足、组内等价证据命中任意一个即可”。

主报告保留 HitRate@3、Recall@3、Precision@3、MRR、无答案空结果率、平均返回片段数、P90/P95 耗时和执行错误数。指标只评价证据检索，不等于最终回答准确率。

### Agent 行为评估

- 30 个场景，固定使用 `HYBRID_RERANK`，不重复比较三种检索策略。
- 10 个单工具场景、5 个知识/实时数据路由、5 个澄清决策、4 个多轮场景、3 个安全场景和 3 个异常/空结果场景。
- 检查实际工具名称、关键参数、回答约束、草稿和知识来源，不只判断 HTTP 是否成功。

主报告包含场景通过率、动作选择正确率、工具选择正确率、必需参数正确率、回答断言通过率、澄清决策正确率、多余澄清率、多轮/安全/异常处理通过率、P90/P95 耗时和执行错误数。

## 固定配置与运行边界

- 不划分开发集和测试集，不基于这 120 个用例调参；报告只表示当前固定配置的表现。
- 真实检索使用 Qdrant、Embedding 和 Reranker；Agent 行为使用真实 Chat Model 和真实业务工具。
- `behavior-chat` 只在评估开关启用时返回非敏感工具名称和参数；普通聊天响应保持不变。
- Python 运行器自动创建临时用户、订单和安全隔离数据，结束后删除本轮 MySQL 数据并恢复库存。
- 完整运行包含 270 次检索请求和约 34 次模型对话，不放入日常单元测试。

后端至少启用：

```properties
SMARTMALL_AGENT_ENABLED=true
SMARTMALL_AGENT_EVALUATION_ENABLED=true
SMARTMALL_AGENT_KNOWLEDGE_PROVIDER=qdrant
SMARTMALL_AGENT_KNOWLEDGE_TOP_K=3
SMARTMALL_RERANK_ENABLED=true
SMARTMALL_AGENT_REQUESTS_PER_WINDOW=200
```

启动 Docker 与后端后，直接运行 `smartmall-test/rag_evaluation/run.py`。综合 JSON 与 Markdown 报告生成到 `smartmall-test/reports/agent-evaluation`。
