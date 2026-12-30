# MVCC 与 ReadView：逐个判断事务版本可见性

读事务建立视图时，事务 101 和 104 仍在写，102 与 103 已提交。为什么 103 可以读，101 却不能？只比较版本号和当前事务号会给出错误答案。

![流程图 · 读取版本事务号 → 检查自身写入 → 比较最小活跃号 → 比较分配上界 → 查活跃集合 → 必要时回溯 undo](../../../figures/mysql-view.svg)

## 把容易看反的上下界写成数字

[MySQL 8.4.0 · read0types.h 第 163 行](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/storage/innobase/include/read0types.h#L163) · `ReadView::changes_visible`

ReadView::prepare 保存创建者、活跃读写事务集合和分配边界。设 m_ids 为 [101,104]，m_up_limit_id 为 101，m_low_limit_id 为 105，创建者与下面几个版本不同。名字中的 up 对应较小的边界。小于 101 可见，大于等于 105 不可见。中间区间还要二分查找 m_ids，命中表示建视图时仍活跃。

changes_visible 对创建者自己的版本有例外，因此快照读可以看到本事务刚写入的值。对其他事务，104 后续提交不会改写已有视图里的集合。读到当前版本不可见时，引擎尝试重建更早版本；如果追到插入前还没有记录，查询返回空。

## 从创建视图到检查单行

打开 [ReadView::prepare](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/storage/innobase/read/read0read.cc#L447)。若活跃读写集合为空，m_up_limit_id 回退到 m_low_limit_id。两条界线重合后，中间需要二分的区间也为空。新事务在此后才取得的写事务号仍落在不可见一侧。若把空集合直接解释成所有版本可见，就会错误放行未来写入。

## 按源码判断一条版本链

```text
版本 106 → 超过分配边界，回退
版本 104 → 在活跃集合，回退
版本 103 → 区间内且不在集合，返回
```

这是可见性算法的手算输入。isolation.py 另用真实连接在 BEGIN 之后、首次普通读之前提交 n=3，随后依次提交 4、5、6。读者仍看到 3，锁定读看到 6，自己减一后普通读看到 5。

一般 RR 事务从首次一致性读建立快照，START TRANSACTION WITH CONSISTENT SNAPSHOT 在适用隔离级别可提前建立。m_low_limit_no 是与清理相关的序列边界，别拿它替换版本可见性检查的 m_low_limit_id。

[对照实验源码](../../../../labs/mysql/isolation.py) · [返回专题路线](map.md)

[运行环境与验收条件](../../../../labs/mysql/README.md)
