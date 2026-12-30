# Buffer Pool：命中内存后为什么仍会等待

一条主键查询变慢，监控显示缓冲池命中率 99.9%。若每秒逻辑请求量是两百万，即便只有千分之一未命中，仍可能每秒发生约两千次需要读入页面的请求。平均比率还会掩盖热点争用。

![架构图 · 表空间与页号 → 页哈希定位 → 缓冲帧 → LRU 维护 → 脏页链表 → 后台刷页](../../../figures/mysql-buffer.svg)

## 从 page_id 到可访问的 frame

[MySQL 8.4.0 · buf0buf.cc 第 4230 行](https://github.com/mysql/mysql-server/blob/mysql-8.4.0/storage/innobase/buf/buf0buf.cc#L4230) · `Buf_fetch<T>::single_page`

InnoDB 按表空间编号和页号定位页面。查找缓冲块时，还要区分页面已可用、正在被读入、正在被移除等状态。找到描述符不意味着能立即读取内容。固定页面使其在使用期间不被置换，页 latch 保护页结构的短期一致性，事务记录锁则保护逻辑并发。三者释放时机不同。

同一脏页可以同时出现在 LRU 与 flush list 中。前者服务于空间复用，后者帮助推进持久化进度。扫描读入的页通过冷热分段减少对热点的冲击。若可复用页紧张，前台可能等待刷脏。增加缓存容量也不能消除一个事务长期占有行锁的问题。

## 乐观获取为什么可以返回空

single_page 对 get 返回的 DB_NOT_FOUND 与乐观模式下遇到 BUF_IO_READ 分别处理。前者说明这次查找没有得到目标，后者说明缓冲块仍在读取。两条分支都可能向上返回空指针。分析火焰图时若只统计返回空的次数，会把无法立即使用与真正缺页混在一起。继续看具体调用者会重试、等待还是退回普通读取路径。

## 在相同负载窗口取两次全局计数

以下为实验库内的观察语句。表名、文件名和权限按具体实例调整，脚本创建的随机表在退出前会清理。

```sql
SHOW GLOBAL STATUS WHERE Variable_name IN
('Innodb_buffer_pool_read_requests','Innodb_buffer_pool_reads',
 'Innodb_buffer_pool_wait_free','Innodb_buffer_pool_pages_dirty');
```

先取基线，运行 mysql_plan.py 后再采集。以 reads 增量除以 read_requests 增量估算物理读比例，分母为零或服务重启时放弃该窗口。pages_dirty 是瞬时值，不能把两次差值当作总刷页量。

若 wait_free 上升，补看磁盘写延迟与检查点压力。若只有某一订单变慢，先找阻塞事务。全局计数包含建表、装载和其他会话，不能把差值全归给最后一条 SELECT。

[对照实验源码](../../../../labs/mysql_plan.py) · [返回专题路线](map.md)

[运行环境与验收条件](../../../../labs/mysql/README.md)
