# 两阶段提交与组提交：怎样协调 redo 和 binlog

更新已进入 InnoDB，但复制依据的是 Server 层 binlog。若一个持久化而另一个丢失，主库恢复结果就可能与副本分叉。两阶段协调解决的是提交决定，组提交解决的是共享写入与同步成本。

![时序图 · InnoDB,协调器,binlog · 准备事务 → FLUSH 合并写入 → SYNC 持久化成功 → 完成引擎提交](../../../figures/mysql-commit.svg)

## 沿三个队列追踪一组事务

[MySQL 8.4.0 · binlog.cc 第 8974 行](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/sql/binlog.cc#L8974) · `MYSQL_BIN_LOG::ordered_commit`

对于开启 binlog、需要两阶段协调的普通 InnoDB 写事务，先从 ha_commit_trans 追到 prepare 路径，再看 MYSQL_BIN_LOG::commit 与 ordered_commit。FLUSH 阶段合并一批会话缓存并写文件，SYNC 根据 sync_binlog 等条件执行同步，COMMIT 在通常的有序提交配置下推进引擎提交。队列切换时可能由领队线程代为工作，不能只跟踪业务线程的系统调用。

考虑已准备但尚未完成引擎提交的内部事务。恢复时可按持久化 binlog 中完整事务的 XID 对照引擎准备状态。存在完整提交依据时完成提交，缺失时回滚。该推演针对普通内部协调流程，外部 XA PREPARE 的恢复语义要分开。客户端是否收到应答又是另一个独立问题。

## 按三个函数设置阅读断点

先读 [ha_commit_trans](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/sql/handler.cc#L1634) 中事务范围与参与者判断，再看 [ha_prepare_low](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/sql/handler.cc#L2323) 对参与引擎的准备调用，最后读 [MYSQL_BIN_LOG::commit](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/sql/binlog.cc#L8192)。区分语句结束和整个事务结束。显式事务里某一条 UPDATE 执行成功，不意味着该事务已经进入最终组提交队列。

## 建立故障点矩阵

```text
prepare 前失败         → 无成功提交依据
已准备，日志事务不完整 → 恢复时回滚该内部事务
完整事务已持久化       → 可以据此完成准备事务
提交后应答丢失         → 客户端按业务请求号查询
```

实验启用 sync_binlog=1 与 innodb_flush_log_at_trx_commit=1。多个事务可共享一次同步，值为 1 并不要求每条 UPDATE 各调用一次 fsync。若调大组提交等待窗口，可能提高单次同步承载量，也会增加低流量时的等待。

双实例实验故意终止未提交事务，未注入精确的 FLUSH 或 SYNC 故障。上面矩阵属于源码路径推演。生产验证需结合持久性配置、提交延迟分位数以及每次同步承载的事务量。

[对照实验源码](../../../../labs/mysql/topology.sh) · [返回专题路线](map.md)

[运行环境与验收条件](../../../../labs/mysql/README.md)
