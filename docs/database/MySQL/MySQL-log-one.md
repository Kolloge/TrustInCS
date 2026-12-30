# InnoDB redo log 与 binlog

源码延伸 · [组提交](source/commit.md) · [崩溃恢复](source/recovery.md) · [复制进度](source/gtid.md)

## 一次 COMMIT 穿过了哪些持久化边界？

![一次 COMMIT 穿过了哪些持久化边界？](../../figures/mysql-log.svg)

以下讨论 MySQL 8.4 开启 binlog、单个 InnoDB 本地事务的常见路径。在 [MYSQL_BIN_LOG::ordered_commit](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/sql/binlog.cc) 中跟踪 FLUSH、SYNC、COMMIT 三个组提交阶段。组内可以合并同步操作，不能根据一次磁盘同步就断定只有一个事务提交。图中省略了并发队列和错误分支。

### 两个故障点为何给出不同结论

- prepare 已完成，事务的 binlog 记录没有完整持久化。恢复需要结合持久化的提交证据决定是否回滚准备中的事务。
- 服务端已经提交，返回包在网络中丢失。客户端看到超时，重连后可能已能查询到该业务号。此时直接生成新业务号重试会绕过去重。

用 `SELECT @@log_bin, @@sync_binlog, @@innodb_flush_log_at_trx_commit;` 保存环境。分别记录日志是否启用、binlog 同步策略、redo 写入与同步策略。再观察 [支付案例](../../cases/order.md) 中的唯一事件号如何处理未知结果。下面的双连接实验能验证提交可见性，不能等价验证断电恢复。

在仓库根目录运行 [实验源码](../../../labs/mysql_reads.py)。环境依赖见 [实验指南](../../../labs/README.md)。

```sh
python3 labs/mysql_reads.py
```

继续阅读 [MySQL 基础](MySQL-base-one.md)。

假设库存从 10 扣到 9，事务已提交，数据页还没写回表空间，数据库此时崩溃。只要对应的重做记录已持久化，InnoDB 就能在恢复时重放必要的页面修改。

| 日志 | 谁维护 | 回答的问题 |
| --- | --- | --- |
| redo log | InnoDB | 崩溃后怎样恢复尚未写回的数据页？ |
| undo log | InnoDB | 回滚或一致性读取需要的旧版本从哪里来？ |
| binlog | MySQL Server | 如何复制变更，或从备份继续恢复到目标时间点？ |

redo 空间在检查点推进后可循环复用。binlog 按文件追加和轮换。要恢复误删前的数据，需要可用的基础备份和之后连续的二进制日志，不能只依赖 redo。

## 为什么需要两阶段提交？

以开启 binlog 的普通 InnoDB 事务为例，简化顺序如下。

1. InnoDB 准备提交，事务进入 prepare 状态。
2. Server 写入事务的 binlog 事件。
3. InnoDB 完成提交。

若在第二步附近崩溃，恢复时要核对处于 prepare 状态的事务是否有完整的 binlog 提交记录。有对应记录则提交，否则回滚。写入和持久化之间还存在差别，分析断电风险需要结合 sync_binlog 和 innodb_flush_log_at_trx_commit 的配置。

## 一条 SQL 会产生多少日志？

STATEMENT 记录语句，使用 UUID() 等非确定性函数时重放可能产生不同结果。ROW 记录行变更，MIXED 可按语句切换。一次更新十万行时，ROW 的体积受影响行数、行宽和行镜像配置影响，没有固定倍数。

[MySQL 8.4 二进制日志](https://dev.mysql.com/doc/refman/8.4/en/binary-log.html)

---

[返回 TrustInCS 目录](../../../README.md)
