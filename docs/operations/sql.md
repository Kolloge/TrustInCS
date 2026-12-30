# 慢 SQL 的证据链与索引实验

MySQL 8.4 示例。用户订单页按时间倒序取最近 20 条。先把连接池等待、锁等待和 SQL 执行分开。若只有少量大客户慢，保留不同数据规模的参数组。

```sql
EXPLAIN ANALYZE
SELECT id, created_at FROM orders
WHERE user_id = 42 AND state = 'PAID'
ORDER BY created_at DESC, id DESC LIMIT 20;
```

[EXPLAIN ANALYZE](https://dev.mysql.com/doc/refman/8.4/en/explain.html) 会实际执行查询。在隔离副本上比较现有索引与候选索引 `(user_id, state, created_at DESC, id DESC)`。前两列定位等值范围，后两列提供稳定顺序。id 解决时间相同的并列问题。

## 看执行树而非只看耗时

记录排序节点、实际行数、循环次数和首行时间。下层扫描 10 万行再返回 20 行，与按索引顺序直接取 20 行的成本不同。多次循环时注意每轮平均行数。对照冷、热缓存重复测试，避免把第二次查询的缓存收益算给索引。

## 反例

如果接口允许省略 state，索引中间的状态分组可能破坏跨状态的时间顺序。另测无状态筛选和深分页。上线前比较索引体积、写入耗时和复制延迟，保留原计划与撤回条件。

---

[返回 TrustInCS 目录](../../README.md)
