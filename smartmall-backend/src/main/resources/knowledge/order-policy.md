# SmartMall 订单与取消规则

## 创建订单

创建订单时系统会校验 SKU、实时价格和库存，并在 MySQL 事务中创建 customer_order、order_item，同时通过条件更新扣减可售库存。创建成功后订单状态为 PENDING_PAYMENT。

## 幂等与重复提交

相同用户对同一次下单操作应复用同一个 Idempotency-Key。相同 Key 和相同请求返回原订单，不会重复扣库存；相同 Key 对应不同请求内容会被拒绝。

## 取消与超时关单

当前演示版本尚未实现订单取消、超时关单和库存自动释放。PENDING_PAYMENT 不代表系统会自动取消。Agent 不得声称订单已关闭或库存已经返还。
