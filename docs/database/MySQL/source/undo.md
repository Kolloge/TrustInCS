# Undo log：从回滚指针重建历史版本

快照需要库存 3，聚簇页已经是 6。数据库不需要为每个读者单独复制整张表。重建工作发生在读取需要旧版本的记录时。

![流程图 · 定位聚簇记录 → 检查版本可见性 → 解释回滚指针 → 读取更新前信息 → 重建前一版本 → 再次判断可见性](../../../figures/mysql-undo.svg)

## 从 DB_ROLL_PTR 沿更新逆向走

[MySQL 8.4.0 · trx0rec.cc 第 2442 行](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/storage/innobase/trx/trx0rec.cc#L2442) · `trx_undo_prev_version_build`

聚簇记录的 DB_TRX_ID 标识相关修改事务，DB_ROLL_PTR 指向对应回滚信息。若当前版本不可见，row_vers_build_for_consistent_read 调用前一版本构造函数，根据更新前字段、系统列等信息生成旧版本，再次检查可见性。若回滚指针表示插入起点，继续向前就没有该记录。读取旧值不会把共享缓冲页原地改回过去。

事务回滚和一致性读都会用到 undo，但目的不同。前者要撤销未完成修改，后者只为当前读者重建可见内容。插入型 undo 在提交后一般不再需要为快照保存旧行，更新型历史可能被视图继续使用。删除通常先在索引记录中标记，后续才能物理清除。

## 回溯次数与查询返回行数无关

沿 [row_vers_build_for_consistent_read](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/storage/innobase/row/row0vers.cc#L1250) 检查版本构造循环。查询最终只返回一行，也可能为这一行反复解析 undo。把实验里三次提交扩大到数百次，并对比同一时刻新建读视图的连接。两边主键执行计划可以完全一致，历史访问路径却不同。采样时还要排除缓冲页冷热差异。

## 保存点回滚后为什么锁定读是 6

```text
A 建立视图 → 3
B 三次独立提交 → 4、5、6
A 当前读 → 6，保存点后减一 → 5
A 回到保存点 → 当前读 6
```

isolation.py 中的 5 有两个来源。B 曾提交过 5，A 又在当前值 6 上减一得到自己的 5。后者能被 A 的普通读看到，原因是创建者例外。回到保存点后专门用锁定读校验当前值，避免用旧快照错误判断回滚失败。

SAVEPOINT 不是独立提交。回退到保存点也不保证释放之后取得的全部行锁。要确认其他连接是否能修改，还需独立执行冲突写或检查锁表。

[对照实验源码](../../../../labs/mysql/isolation.py) · [返回专题路线](map.md)

[运行环境与验收条件](../../../../labs/mysql/README.md)
