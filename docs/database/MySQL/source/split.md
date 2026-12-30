# 页分裂与主键设计：随机写的成本落在哪

同一批订单，按递增主键装载和乱序装载的最终行数相同，为何占用页数可能不同？要区分记录是否能放进现有页，以及插入位置是否集中。

![流程图 · 尝试页内插入 → 评估重组空间 → 选择分裂点 → 分配新页 → 调整父节点 → 移动并插入](../../../figures/mysql-split.svg)

## 一次分裂牵动哪些页

[MySQL 8.4.0 · btr0btr.cc 第 2305 行](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/storage/innobase/btr/btr0btr.cc#L2305) · `btr_page_split_and_insert`

页内无法直接插入时，重组可能回收碎片。仍然不足才需要考虑结构变化。进入悲观插入路径后，分裂算法根据插入位置和已有记录选择边界，并非机械五五分。新页需要接入同层链接，父节点要能导航到新的范围。父页也放不下时，变化可能向上扩展。

连续追加常集中到右端页，通常有利于局部性，也会形成热点。随机主键使更多叶页参与写入。若主键还更宽，多个二级索引也要携带更多定位信息。把 UUID 字符串换成紧凑二进制能缩小条目，却不必然改变键值到达顺序。比较时应将宽度和顺序拆成两个变量。

## 对照三个分裂点选择函数

从 [分裂方向判断](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/storage/innobase/btr/btr0btr.cc#L2391) 追踪 btr_page_get_split_rec_to_right 和 btr_page_get_split_rec_to_left，再看需要让新元组能放入时的 btr_page_get_split_rec。分别标出插入游标、拟移动的首条记录、待插入元组会落在哪一半。连续向右插入和在中间反复插入，即便原页使用率相同，也会走不同的边界判断。

## 如何做可解释的 A/B 实验

以下为实验库内的观察语句。表名、文件名和权限按具体实例调整，脚本创建的随机表在退出前会清理。

```sql
SELECT NAME,COUNT,STATUS FROM information_schema.innodb_metrics
WHERE NAME IN ('index_page_splits','index_page_merge_successful');
```

在独立测试实例由有权限的观察者确认指标已启用。复制 mysql_plan.py 的造数逻辑，一组顺序写入，一组用固定随机种子打乱同一批 id。固定事务大小、表结构和页大小，比较指标增量、索引页数和写入延迟。

该计数覆盖实例上的全部索引。若想单独观察聚簇树，先移除两条二级索引再做对照，最后逐个加回。指标关闭时读取到零不能作为没有分裂的证据。

[对照实验源码](../../../../labs/mysql_plan.py) · [返回专题路线](map.md)

[运行环境与验收条件](../../../../labs/mysql/README.md)
