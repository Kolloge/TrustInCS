# MySQL 源码路线：库存从 2 变成 1，谁能看见

买家收到下单成功，刷新页面却仍看到两件库存。先问三个问题。写事务是否真正提交？读请求是否复用了旧快照？读写是否命中同一个实例？三种原因都可能留下相同截图，处理方式却完全不同。

![架构图 · SQL 执行器 → handler 接口 → InnoDB → 事务缓存 → 二进制日志 → 副本应用](../../../figures/mysql-map.svg)

## 把一次扣减拆成三个可验证的承诺

[MySQL 8.4.0 · handler.cc 第 8079 行](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/sql/handler.cc#L8079) · `handler::ha_update_row`

在新表写入库存 2。执行器决定访问路径，存储引擎在索引记录上协调并发。读 handler::ha_update_row，先找实际 update_row，再看 binlog_log_row 的返回值检查。引擎更新成功后仍可能遇到日志错误，影响行数也不能单独证明事务已提交。

第一层承诺是条件更新命中一行。第二层是服务端完成事务提交，客户端收到确认。第三层是指定副本应用了这个事务，且读者创建了足够新的视图。把 SQL 响应、提交结果、GTID 和读取节点放入同一条请求记录，才能判断问题发生在哪一层。

## 先跑两条互相独立的证据链

```bash
python3 labs/mysql_reads.py
bash labs/mysql/topology.sh
```

第一条只用一个实例，RR 的三次读应为 2、2、1。第二条使用两个临时实例，暂停副本应用后能稳定读到旧值。前者切换到主库也不会自动更新已有快照，后者提高隔离级别也无法制造尚未重放的数据。

以 MySQL Community Server 8.4.0 的发布标签固定源码行号。CI 使用 mysql:8.4 的维护版本，补丁和统计信息可能改变计划文本。图中省略错误分支，命令从仓库根目录执行。先按实验指南准备环境，拓扑脚本独立运行。

## 选一条路径开始

### 一条 UPDATE 访问了哪些页

- [InnoDB 写路径：条件扣减如何防止超卖](engine.md)
- [Buffer Pool：命中内存后为什么仍会等待](buffer.md)
- [B+ 树查找：从根页到二级索引回表](tree.md)
- [页分裂与主键设计：随机写的成本落在哪](split.md)

### 同一行为什么读到不同版本

- [MVCC 与 ReadView：逐个判断事务版本可见性](view.md)
- [四种隔离级别：快照读、当前读与幻读](isolation.md)
- [Undo log：从回滚指针重建历史版本](undo.md)
- [Purge 与长事务：提交后历史为何仍增长](purge.md)

### 一次等待怎样变成死锁

- [记录锁、间隙锁与 Next-Key：空结果为何挡住插入](locks.md)
- [死锁检测：从等待图到完整事务重试](deadlock.md)

### 如何恢复一笔已确认的交易

- [Redo log 与 WAL：提交时究竟等什么](redo.md)
- [检查点与崩溃恢复：已提交的 1 和未提交的 99](recovery.md)
- [Binlog 事件：一条 UPDATE 在日志里长什么样](binlog.md)
- [两阶段提交与组提交：怎样协调 redo 和 binlog](commit.md)

### 副本何时能读到订单

- [主从复制：从 binlog 到 relay log 与并行应用](replication.md)
- [GTID 等待：如何实现写后读一致性](gtid.md)

### 从查询计划到稳定分页

- [联合索引与范围优化：等值、区间和有序输出](optimizer.md)
- [EXPLAIN ANALYZE 实战：读取 1000 行还是 20 行](plan.md)
- [深分页：复合游标如何避免重复与漏单](pagination.md)

[单实例实验](../../../../labs/mysql_reads.py) · [双实例实验](../../../../labs/mysql/topology.sh)

[运行环境与验收条件](../../../../labs/mysql/README.md)
