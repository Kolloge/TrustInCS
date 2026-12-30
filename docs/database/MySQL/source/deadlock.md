# 死锁检测：从等待图到完整事务重试

A 从账户 1 转给 2，B 同时从 2 转给 1。两个事务都先扣自己的付款行，然后尝试更新对方持有的记录。如果只靠 sleep 错开线程，很难稳定重放。实验用屏障把两个连接停在各自第一次更新之后。

![时序图 · 转账 A,锁管理器,转账 B · 持有 1，请求 2 → 持有 2，请求 1 → 示例选择 B 回滚 → A 获得 2 并提交](../../../figures/mysql-deadlock.svg)

## 检测到候选环时为什么还要复查

[MySQL 8.4.0 · lock0wait.cc 第 1164 行](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/storage/innobase/lock/lock0wait.cc#L1164) · `lock_wait_check_candidate_cycle`

等待关系 A → B、B → A 看似足够，检测器取完快照后，某个等待可能已经解除，槽位还可能被复用。lock_wait_check_candidate_cycle 先验证事务仍在原等待槽，再验证依旧处于等待状态，然后才选择牺牲者并处理死锁。回滚成本会影响选择，应用不能假设最后发起请求的一方必败。

1213 对应被选中的事务回滚。1205 在默认配置下通常只取消超时语句，事务先前写入和持锁可能仍在。异常处理应显式回滚并归还干净连接。重试应从整个业务事务开始，带次数上限、随机退避和请求幂等键，避免重复触发事务外的付款动作。

## 在等待消失之前保留证据

在实验库用有权限的第三个连接观察下面的等待边。事务号用于定位请求者与阻塞者，锁标识用于回查命中的索引和键。普通短死锁往往来不及采到，采不到边不能否定 1213。

```sql
SELECT w.REQUESTING_ENGINE_TRANSACTION_ID AS waiter,
       w.BLOCKING_ENGINE_TRANSACTION_ID AS blocker,
       l.INDEX_NAME, l.LOCK_MODE, l.LOCK_DATA
FROM performance_schema.data_lock_waits AS w
JOIN performance_schema.data_locks AS l
  ON l.ENGINE = w.ENGINE
 AND l.ENGINE_LOCK_ID = w.REQUESTING_ENGINE_LOCK_ID;
```

## 验证结果时为什么先对余额排序

```bash
python3 labs/mysql_deadlock.py
```

两笔转账均为 10，初始各 100。预期一个 committed 和一个 deadlock，排序后余额 90、110。若两个都提交则是 100、100，虽然总额仍守恒，却没有验证出目标冲突。脚本把 1205 视为失败，避免误判为死锁。

修复时双方先按账户号升序逐行锁定，再按业务方向计算。还需统一辅助表和唯一键的访问顺序。事后可看 SHOW ENGINE INNODB STATUS 的最近死锁，实时等待表通常已看不到被解除的环。

[对照实验源码](../../../../labs/mysql_deadlock.py) · [返回专题路线](map.md)

[运行环境与验收条件](../../../../labs/mysql/README.md)
