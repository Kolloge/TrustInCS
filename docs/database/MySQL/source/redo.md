# Redo log 与 WAL：提交时究竟等什么

交易已确认，数据页却还留在 Buffer Pool。如果此时 mysqld 退出，已提交更新如何恢复？先把事务提交等待的日志进度与脏页写回进度区分开。

![流程图 · 小事务生成 redo → 写入日志缓冲区 → 等待连续可写区 → 写入日志文件 → 按策略同步介质 → 唤醒等待者](../../../figures/mysql-redo.svg)

## 沿 end_lsn 和 flush_to_disk 判断等待条件

[MySQL 8.4.0 · log0write.cc 第 1086 行](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/storage/innobase/log/log0write.cc#L1086) · `log_write_up_to`

InnoDB 的 mini-transaction 保护一组底层页面操作并生成相应 redo，一笔 SQL 事务可包含多个这样的操作。LSN 标识日志进度。并发提交者可以共享一次推进，写入位置 write_lsn 与已同步位置 flushed_to_disk_lsn 具有不同意义。log_write_up_to 的目标位置已经满足时，不需要每个调用者各执行一次 fsync。

WAL 要求在相应脏页落盘之前，恢复这些修改所需的日志先持久化。innodb_flush_log_at_trx_commit 为 1 时提交路径要求写入并刷新；2 通常在提交写文件、周期性刷新；0 主要靠周期性写入与刷新。周期受调度和配置影响，不能承诺最多恰好损失一秒。

## 以三个位置手算是否需要继续等

假设写到文件的位置为 1200，已同步位置为 1100，调用者要等到 1150。只要求写文件时已有进度足够。若 flush_to_disk 为真，必须等同步进度再推进至少 50。另一个会话将已同步位置推到 1300 后两个目标都满足。这个分支解释了为什么一次同步能唤醒多个提交者，不能据此推算每次同步精确包含几笔业务交易。

## 对照两种持久化设置和事务结果

以下为实验库内的观察语句。表名、文件名和权限按具体实例调整，脚本创建的随机表在退出前会清理。

```sql
SELECT @@innodb_flush_log_at_trx_commit,@@sync_binlog;
SHOW GLOBAL STATUS LIKE 'Innodb_redo_log%';
```

topology.sh 将两项都设为 1。已提交的库存 1 与未提交的 99 都可能产生 redo。恢复需要结合事务状态处理未完成修改。看到重启后只剩 1 并不能证明日志中从来没有 99。

redo 不是业务 SQL 的文本重放，也不能单独给出整个服务的恢复点。还需检查 binlog 同步、存储设备对刷新承诺的实现以及副本是否已经应用。

[对照实验源码](../../../../labs/mysql/topology.sh) · [返回专题路线](map.md)

[运行环境与验收条件](../../../../labs/mysql/README.md)
