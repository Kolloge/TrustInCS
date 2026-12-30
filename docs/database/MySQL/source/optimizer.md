# 联合索引与范围优化：等值、区间和有序输出

把索引列按“区分度最高放最前”排列，可能把需要的排序顺序切碎。订单页同时有两个等值条件、时间倒序和固定条数。目标是尽可能早地得到正确的前 20 行。

![流程图 · 拆解谓词 → 构造索引区间 → 估算读取代价 → 比较候选路径 → 选择有序访问 → 验证计划](../../../figures/mysql-optimizer.svg)

## 把查询写成复合键上的连续区间

[MySQL 8.4.0 · range_optimizer.cc 第 484 行](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/sql/range_optimizer/range_optimizer.cc#L484) · `test_quick_select`

feed(buyer,state,created_at DESC,id DESC) 中，前两列固定后，剩下的键已经按目标顺序排列。同一秒的多笔订单再用 id 决胜。若去掉 state 等值，买家名下不同状态形成多个分段，每段内部有序却不保证全局时间有序。若改成 buyer 范围，也要重新判断跨买家的顺序。

test_quick_select 是范围访问评估入口之一。区间构造、成本估算、是否覆盖和最终排序需求是不同问题。遇到范围后，后续列未必能继续收紧所有扫描边界，但仍可能用于索引条件下推、覆盖或排序。不能把“范围后全部失效”当作诊断结论。最终选中的等值 ref 访问也不等于一定经过某个 range 迭代器。

## 等值前缀之后的两种排序

索引后缀是 created_at DESC、id DESC。两个字段都改成 ASC 可考虑反向扫描。若只把 id 改为 ASC，同一时间戳内要求的顺序就不同，简单反向扫描会同时翻转两列，不能满足混合顺序。检查是否出现额外排序，并用包含同秒多笔订单的数据核对结果。

## 把强制路径拿掉再检查代价

以下为实验库内的观察语句。表名、文件名和权限按具体实例调整，脚本创建的随机表在退出前会清理。

```sql
EXPLAIN FORMAT=TREE SELECT id,created_at FROM orders
WHERE buyer=2 AND state='PAID'
ORDER BY created_at DESC,id DESC LIMIT 20;
```

在 mysql_plan.py 的 finally 清表前，把这条查询的 orders 替换为脚本变量 table。比较不带提示与两种强制路径。若实际数据按买家倾斜，不同参数的最佳策略可能不同，需分别抽取头部买家和长尾买家。

不要为每条查询都叠加宽覆盖索引。估算二级索引空间、写放大、缓存驻留和批量导入耗时。若考虑删除 buyer_only，先检查只按 buyer 统计的查询是否依赖较窄的索引。

[对照实验源码](../../../../labs/mysql_plan.py) · [返回专题路线](map.md)

[运行环境与验收条件](../../../../labs/mysql/README.md)
