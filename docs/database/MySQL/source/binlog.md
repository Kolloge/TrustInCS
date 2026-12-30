# Binlog 事件：一条 UPDATE 在日志里长什么样

想知道库存何时从 2 变为 1，为什么在 ROW 格式 binlog 里搜索原始 UPDATE 文本经常找不到？先把逻辑事务、事件以及文件位置分开。

![流程图 · 修改行记录 → 缓存行事件 → 确定事务边界 → 写入日志文件 → 同步日志 → 供副本读取](../../../figures/mysql-binlog.svg)

## 从事务缓存追到行事件

[MySQL 8.4.0 · binlog.cc 第 7054 行](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/sql/binlog.cc#L7054) · `MYSQL_BIN_LOG::write_event`

Server 层的 binlog 面向复制和时间点恢复。事务型表的修改先组织到会话相关缓存中，提交时按事务边界输出。跟踪 write_event 时注意事件选择的缓存、过滤与错误处理；行修改还应回到 handler 的 binlog_log_row 和待写行事件路径。多条行变化可以打包，事件数和 SQL 条数没有固定比例。

在开启 GTID 的简单 InnoDB 更新中，可沿 GTID、事务开始标记、Table_map、Update_rows、Xid 理解一次提交。Table_map 建立事件中表编号与实际库表等信息的关联。行前镜像用于定位记录，后镜像描述变化。binlog_row_image 影响保留列，MINIMAL 不能保证留下完整旧行。DDL 即便使用 ROW 也可能通过 Query 事件记录。

## 三种位置标识不要混用

文件名与字节位置定位某台服务器的一条日志流，切换来源后不能原样挪用。GTID 标识逻辑事务，跨实例跟踪时仍要确认复制过滤策略。InnoDB LSN 用于本地日志与恢复进度。一个事务可能包含多个行事件和许多底层 redo 记录，三者无法按固定倍率换算。

## 观察实验中真正产生的事件

以下为实验库内的观察语句。表名、文件名和权限按具体实例调整，脚本创建的随机表在退出前会清理。

```sql
SHOW BINARY LOG STATUS;
SHOW BINLOG EVENTS IN 'binlog.000001' FROM 4 LIMIT 80;
```

示例文件名和位置应替换为实际捕获的边界。topology.sh 从应用建库前保存的位点读取事件类型，本次执行记录了一个 Update_rows。脚本只汇总类型，查看行值需对同一个日志副本使用 mysqlbinlog 的 DECODE-ROWS 与详细输出选项。

做时间点恢复先还原可验证的完整备份，按与备份一致的坐标在隔离实例重放，停在错误事务之前并校验业务约束。不能仅按某一秒截断并假定这秒只有一笔事务。解码后的注释也不等同于可安全逆向执行的补偿 SQL。

[对照实验源码](../../../../labs/mysql/topology.sh) · [返回专题路线](map.md)

[运行环境与验收条件](../../../../labs/mysql/README.md)
