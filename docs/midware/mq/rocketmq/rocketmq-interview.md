# 消费成功后为什么还会重复扣款

## 重平衡之后，为什么会再次拿到上一条消息？

![重平衡之后，为什么会再次拿到上一条消息？](../../../figures/mq-offset.svg)

设消费进度表示下一条要读取的逻辑位点。原消费者已完成位点 18 的业务写入，但 Broker 上的进度仍为 18。此时切换所有者，新消费者拿到 18 就可能再次处理。位点 19 的持久化与业务数据库提交没有共享事务。

### 从客户端源码找窗口

阅读 4.9.8 的 [ConsumeMessageConcurrentlyService.processConsumeResult](https://github.com/apache/rocketmq/blob/rocketmq-all-4.9.8/client/src/main/java/org/apache/rocketmq/client/impl/consumer/ConsumeMessageConcurrentlyService.java)，区分监听器返回、失败消息回送、本地 ProcessQueue 移除和更新进度。再看 [RemoteBrokerOffsetStore](https://github.com/apache/rocketmq/blob/rocketmq-all-4.9.8/client/src/main/java/org/apache/rocketmq/client/consumer/store/RemoteBrokerOffsetStore.java) 的 updateOffset 与 persistAll。更新本地内存和 Broker 持久化是两次不同的动作。

### 实测乱序完成时，位点为何不能按最大值提交？

执行 `sh labs/framework/run.sh`。其中 [Offsets.java](../../../../labs/framework/Offsets.java) 直接调用 [ProcessQueue.removeMessage](https://github.com/apache/rocketmq/blob/rocketmq-all-4.9.8/client/src/main/java/org/apache/rocketmq/client/impl/consumer/ProcessQueue.java)。先放入 18、19、20 三条消息，再模拟它们按 19、18、20 的顺序完成。

| 刚移除 | 仍待处理 | 返回的候选位点 |
| --- | --- | --- |
| 19 | 18、20 | 18 |
| 18 | 20 | 20 |
| 20 | 空 | 21 |

内部 TreeMap 按逻辑偏移排序。仍有消息时，取最小未完成位置。集合清空后，使用此前的最大队列偏移加一。若第一步就按 19+1 提交，故障恢复可能跳过尚未完成的 18。反过来，从 18 恢复时已经成功的 19 可能重放，所以消费者仍然需要幂等。

这里的返回值是客户端本地候选进度。监听器失败回送、队列移交和 Broker 保存位点属于后续路径，脚本没有连接 Broker。

### 设计一个能判定失败的测试

先把初始库存设为 2，避免库存不足掩盖重复扣减。在库存提交后让处理步骤中断，保留同一事件号，再次投递。验收条件是两次尝试、一次扣减、一条处理记录。下面的 before_ack 用例只模拟业务窗口。真实集群还需跟踪 consumerGroup、queueId、queueOffset 和客户端实例变化。

在仓库根目录运行 [实验源码](../../../../labs/outbox.py)。环境依赖见 [实验指南](../../../../labs/README.md)。

```sh
python3 labs/outbox.py
```

继续阅读 [RocketMQ最佳实践](rocketmq-practice.md)。

## 数据库提交后，确认前进程退出会怎样？

消费端未完成确认，消息可能再次投递。用稳定的业务事件号识别同一笔扣款。重发可能生成新的消息 ID，订单号又可能对应多次合法扣款。

## 先查再插能去重吗？

两个消费者可能同时查到空结果。用唯一约束竞争处理权，将去重记录和本地账务变更放进同一事务。只有确认同一事件已成功提交后才把重复投递当成功。

## 毒消息怎么办？

区分暂时不可用和字段非法。跟踪重试次数与死信积压，修正原因后按原事件号回放。外部支付接口还需支持幂等请求或状态查询，详见 [订单案例](../../../cases/order.md)。

[延伸阅读](https://rocketmq.apache.org/docs/featureBehavior/10consumerretrypolicy/)

---

[返回 TrustInCS 目录](../../../../README.md)
