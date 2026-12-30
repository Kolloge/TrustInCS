# 主从复制：从 binlog 到 relay log 与并行应用

源库写成功，副本的接收线程也在运行，为什么订单还查不到？复制路径至少有传输和应用两段，接收完成并不代表行已经对新事务可见。

![架构图 · 源库提交 → 复制接收线程 → 中继日志 → 应用协调线程 → 并行工作线程 → 副本事务提交](../../../figures/mysql-replication.svg)

## 按线程职责拆开积压

[MySQL 8.4.0 · rpl_replica.cc 第 5317 行](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/sql/rpl_replica.cc#L5317) · `handle_slave_io`

源库向副本发送 binlog，接收线程读取并写入 relay log。沿 handle_slave_io 查连接、请求日志流和入队过程，再转到 handle_slave_sql。并行复制下，协调线程根据事务依赖分发工作，worker 执行事务。保留提交顺序时，一个慢事务还可能阻挡后续已完成执行的事务提交。

查看 SHOW REPLICA STATUS 时先区分 Replica_IO_Running 和 Replica_SQL_Running。Retrieved_Gtid_Set 描述接收侧进度，Executed_Gtid_Set 还可能包含副本本地事务。应限定到关注的来源与事务集合。Seconds_Behind_Source 受线程状态和时间估算影响，单独为 0 不构成某笔交易已生效的证明。

## 如何证明事件已接收但尚未应用

在停止应用期间，用目标 GTID 替换下面的占位值。接收集合包含该事务而已执行集合尚未包含时，延迟落在接收之后。若两者都未包含，先核对来源、通道和网络。

```sql
SET @target = 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa:42';
SELECT CHANNEL_NAME, SERVICE_STATE,
       GTID_SUBSET(@target, RECEIVED_TRANSACTION_SET) AS received,
       GTID_SUBSET(@target, @@GLOBAL.gtid_executed) AS applied
FROM performance_schema.replication_connection_status;
```

## 让副本保持在线，只暂停应用

以下为实验库内的观察语句。表名、文件名和权限按具体实例调整，脚本创建的随机表在退出前会清理。

```sql
STOP REPLICA SQL_THREAD;
SHOW REPLICA STATUS;
START REPLICA SQL_THREAD;
```

这三步仅说明实验内部控制点，直接运行 topology.sh 即可。应用暂停后源库扣减，副本保留旧值。接收线程未被要求停止；要证明事件已经抵达，还应检查 RECEIVED_TRANSACTION_SET，不能仅凭旧读确定延迟在哪一段。

当接收停滞时看连接状态、来源位点和日志保留。当接收推进而应用不动，检查 performance_schema 中 replication_applier_status_by_worker 的错误、长事务与副本端锁等待。跳过失败事务会破坏一致性，应先找数据分歧的原因。

[对照实验源码](../../../../labs/mysql/topology.sh) · [返回专题路线](map.md)

[运行环境与验收条件](../../../../labs/mysql/README.md)
