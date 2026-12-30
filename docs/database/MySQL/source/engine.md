# InnoDB 写路径：条件扣减如何防止超卖

两个请求都从缓存看到库存 1。若都先在 Java 中算出新值 0，然后无条件覆盖数据库，最后库存仍为 0，但业务可能发出两张成功凭证。要让数据库判断谁获得最后一件。

![流程图 · 定位候选行 → 锁定当前记录 → 判断剩余库存 → 构造新行 → 调用存储引擎 → 检查提交结果](../../../figures/mysql-engine.svg)

## 从候选记录到真正修改的记录

[MySQL 8.4.0 · sql_update.cc 第 367 行](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/sql/sql_update.cc#L367) · `Sql_cmd_update::update_single_table`

单表 UPDATE 在优化阶段评估可用键和范围，执行时从访问路径取候选行，判断条件，再把新旧记录交给 handler。主键等值访问缩小扫描范围。第二个写者遇到同一记录上的排他锁，需要等待或报错。前者提交扣减后，后者依据可更新版本重新判断 n > 0，库存为 0 就不能再扣。

这条语句把条件和修改放在同一个数据库操作内。业务还要把订单写入与扣减放入同一事务，零行时回滚订单。若连接在提交响应前断开，结果未知，使用请求号唯一约束和订单查询消歧。简单重试 n=n-1 会在库存充足时重复扣款。

## 继续追到 InnoDB 的更新向量

在 [ha_innobase::update_row](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/storage/innobase/handler/ha_innodb.cc#L9956) 找到 calc_row_difference 与 row_update_for_mysql。前者根据新旧行组织变化字段，后者把工作交给 InnoDB 行更新路径。若只改库存且它不属于任何二级键，通常不需要把所有二级索引项重写。若把库存加入排序索引，同一次扣减还会改变二级键的位置。评估读优化时要把这部分写入成本算进去。

## 拆开串行验证与并发证明

以下为实验库内的观察语句。表名、文件名和权限按具体实例调整，脚本创建的随机表在退出前会清理。

```sql
UPDATE stock SET n=n-1 WHERE id=1 AND n>0;
SELECT ROW_COUNT();
```

mysql_reads.py 在库存为 1 时连续执行两次，影响行数依次为 1、0。另一个分支在持锁期间得到 1205。前者验证谓词，后者验证互斥。不要把两次串行执行当作并发压力测试。

若更新可能把值写回原值，驱动的 CLIENT_FOUND_ROWS 选项会影响受影响行数的含义。这里成功命中必然减一，避免了这一歧义。幂等键还应与业务参数绑定，拒绝同号不同订单。

[对照实验源码](../../../../labs/mysql_reads.py) · [返回专题路线](map.md)

[运行环境与验收条件](../../../../labs/mysql/README.md)
