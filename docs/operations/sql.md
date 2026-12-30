# 慢 SQL 的证据链与索引实验

## 在相同数据上比较两棵索引的执行树

实验创建一万条测试订单，十个买家轮流分配，每三个订单中有一个待支付。时间字段故意让多笔订单相同。两条查询只改变 FORCE INDEX，返回的二十行必须连顺序都一样。

| 路径 | 需要核对的节点 | 可能的代价 |
| --- | --- | --- |
| buyer_only | 按买家定位、筛状态、排序 | 更多候选和回表 |
| feed | 按买家和状态定位，按时间与 ID 读取 | 更大的二级索引、额外维护成本 |

先看 EXPLAIN ANALYZE 中各节点的 actual rows 和 loops，再看排序与 Limit 的位置。不要把父子节点耗时相加，父节点通常包含子节点的工作。脚本对返回结果做断言，不对执行毫秒数设阈值。不同机器的热缓存和后台负载会改变时间。

### 改变一个条件复测

去掉 state 条件后，feed 中同一买家的数据先按状态分组，跨状态未必保持全局时间顺序。再移除 FORCE INDEX，观察优化器实际选择。强制路径只用于对照，写进业务 SQL 前还要验证其他参数分布。

在仓库根目录运行 [实验源码](../../labs/mysql_plan.py)。环境依赖见 [实验指南](../../labs/README.md)。

```sh
python3 labs/mysql_plan.py
```

继续阅读 [MySQL 基础](../database/MySQL/MySQL-base-one.md)。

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
