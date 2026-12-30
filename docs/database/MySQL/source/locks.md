# 记录锁、间隙锁与 Next-Key：空结果为何挡住插入

表里只有 10、20、30。A 执行主键等值 FOR UPDATE 查 15，返回零行。B 插入 15 仍然超时。理解这件事要把 SQL 的业务结果和索引访问范围分开。

![时序图 · 事务 A,锁管理器,事务 B · 锁定缺失键 15 → 申请插入意向 → 等待超时 1205 → 回滚并释放间隙锁](../../../figures/mysql-locks.svg)

## 把每把锁标在索引顺序上

[MySQL 8.4.0 · lock0lock.cc 第 1821 行](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/storage/innobase/lock/lock0lock.cc#L1821) · `lock_rec_lock_slow`

以 20 为右端点，记录锁只覆盖 20，间隙锁覆盖开区间 (10,20)，普通 Next-Key 覆盖 (10,20]。最大记录之后的间隙可借助 supremum 表达。完整唯一键精确命中现有记录时，通常只锁记录。查找不存在的唯一键时，RR 仍可保护插入位置。

源码里的 LOCK_REC_NOT_GAP 和 LOCK_GAP 区分记录部分和间隙部分。单纯间隙锁之间通常兼容，它们的作用是阻止插入。插入意向锁允许同一间隙不同位置的插入并行，但会受已有间隙保护阻塞。表级 IX 表示计划获取行级排他锁，并不意味着整张表上的写入都互斥。

## 拿到冲突对象之后的三条路径

lock_rec_lock_slow 先判断本事务已有的显式锁是否足以满足请求。已有记录部分时，可只补充所需的间隙部分。发现其他事务冲突后，SKIP LOCKED 可跳过，NOWAIT 立即报错，普通模式才进入等待处理。跳过被锁行会产生不完整结果，适合容许并发领取的队列，不适合核对库存总额。参见 [InnoDB 锁类型](https://dev.mysql.com/doc/refman/8.4/en/innodb-locking.html)。

## 同一个插入动作，只替换 A 的查询

```text
A  RR  SELECT id FROM inventory WHERE id=15 FOR UPDATE → 空集
B      INSERT INTO inventory VALUES(15,2) → 1205
A  RR  改查已存在的 10 → B 可以插入 15
A  RC  改查缺失的 15 → B 可以插入 15
```

真实脚本每轮都回滚插入，避免污染下一轮。READ COMMITTED 一般不为搜索和扫描保留间隙锁，但外键检查与重复键检查有例外。复合唯一索引只给部分列也不等价于完整唯一查找。

上面的区间仅适用于当前表和主键路径。换成二级索引后，排序还包含主键定位列；锁定读也可能需要锁聚簇记录。诊断先取 EXPLAIN 和实际锁记录，再推导影响范围。

[对照实验源码](../../../../labs/mysql/isolation.py) · [返回专题路线](map.md)

[运行环境与验收条件](../../../../labs/mysql/README.md)
