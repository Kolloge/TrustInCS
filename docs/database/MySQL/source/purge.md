# Purge 与长事务：提交后历史为何仍增长

批量删除已经提交，磁盘文件没有缩小，History list length 反而上升。不要把提交完成、历史可回收和表空间归还操作系统当成同一个时刻。

![架构图 · 活跃读视图 → 清理安全边界 → 历史列表 → 批次分派 → 清理工作线程 → 页内空间复用](../../../figures/mysql-purge.svg)

## 先看清理是否被允许，再看执行速度

[MySQL 8.4.0 · trx0purge.cc 第 2237 行](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/storage/innobase/trx/trx0purge.cc#L2237) · `trx_purge_attach_undo_recs`

后台清理需要保证没有仍有效的视图会访问待删历史。长时间持有旧视图的只读事务也可能压住安全边界。trx_purge_attach_undo_recs 在批次预算内分配可处理的工作。若边界不能推进，增加工作线程不会使受保护的旧版本提前消失。

History list length 是回滚段历史列表的长度指标，不能直接按行数或字节数换算。一个大事务和许多小事务即便更改行数相同，也可能得到完全不同的曲线。清理后释放的空间可留在表空间内复用，操作系统文件大小未必下降。

## 怎样识别真正持有旧快照的连接

以下为实验库内的观察语句。表名、文件名和权限按具体实例调整，脚本创建的随机表在退出前会清理。

```sql
SELECT trx_mysql_thread_id,trx_started,trx_state,trx_rows_modified
FROM information_schema.innodb_trx ORDER BY trx_started;
SHOW ENGINE INNODB STATUS;
```

在独立实验库使用有观察权限的账号。把 isolation.py 中 A 首次读后到回滚前的区间拉长，让 B 分批提交。每轮记录 History list length、最老事务与修改速率。释放 A 后继续采样，清理是异步过程。低写入量时曲线可能不明显。

事务开始早只是线索，有些连接尚未建立一致性视图。若旧事务结束后仍持续积压，再看写入速率、清理吞吐和 I/O 饱和度。线上先找连接所属请求和事务边界，避免仅按年龄终止大事务导致长时间回滚。

[对照实验源码](../../../../labs/mysql/isolation.py) · [返回专题路线](map.md)

[运行环境与验收条件](../../../../labs/mysql/README.md)
