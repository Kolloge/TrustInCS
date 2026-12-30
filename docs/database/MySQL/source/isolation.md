# 四种隔离级别：快照读、当前读与幻读

同一个 RR 事务内，普通查询读到 2，紧接着 FOR UPDATE 读到 1。两条语句选择了不同读路径。只记住“可重复读”四个字，解释不了这种结果。

![时序图 · 读者 A,InnoDB,写者 B · 第一次普通读，建立视图 → 扣减并提交 → RR 再读仍为 2 → 锁定读返回当前值 1](../../../figures/mysql-isolation.svg)

## 沿 row_search_mvcc 的锁模式分支阅读

[MySQL 8.4.0 · row0sel.cc 第 4413 行](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/storage/innobase/row/row0sel.cc#L4413) · `row_search_mvcc`

非锁定一致性读根据视图选择版本。READ UNCOMMITTED 可以暴露未提交值，实验在另一个连接回滚之前读到 9。READ COMMITTED 的普通一致性读每条语句取得新视图。REPEATABLE READ 通常复用事务中的视图。SERIALIZABLE 在显式多语句事务内会把普通 SELECT 转成共享锁定读，自动提交的独立只读语句要另看。

FOR UPDATE 获取可锁定的当前版本，可能先等待冲突写者结束。普通 RR 查询重复时不看到别人新插入的行，依靠的是视图。RR 范围锁定读要阻止别人在已锁间隙插入，依靠的是锁。混用两类读可能看到不同集合，不能据此认定快照损坏。

## 一组容易误判的交错读

设 A 在 RR 下读到两行，B 插入第三行并提交。A 再次普通读仍得到两行，改用锁定读可能得到三行。若 A 最初就用覆盖该间隙的范围锁定读，B 的插入则可能等待。要复核差异，记录第一次读的 SQL、索引范围和事务边界，不能只看最后一次返回的数量。

## 按相同顺序重放两组读

```bash
python3 labs/mysql/isolation.py
python3 labs/mysql_reads.py
```

先让 B 未提交写 9，再 A 读，B 回滚，A 重读。然后另起事务测试 B 已提交的情形。RC 的读序列为 2、1、1，RR 为 2、2、1。串行化分支由 A 普通读，B 更新同一行得到 1205，验证了阻塞方向。

若业务要求同一时刻至少一名值班人员，两人各自读到总数 2 后分别更新不同记录，快照可重复也不能自动维护跨行约束。可锁定共同的排班汇总行并按统一顺序复核条件，或把约束改写为原子条件更新。

[对照实验源码](../../../../labs/mysql/isolation.py) · [返回专题路线](map.md)

[运行环境与验收条件](../../../../labs/mysql/README.md)
