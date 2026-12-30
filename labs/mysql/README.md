# MySQL 8.4 实验台

在仓库根目录运行。单实例实验使用 Python 3.12、MySQL 8.4、InnoDB 和已开启的死锁检测。准备一个空的 trust_lab 数据库，实验账号仅授权该库的建表、删表与读写。五个程序各自创建随机表并在 finally 清理。请使用一次性实例。

```bash
python3 -m pip install -r labs/requirements.txt
export LAB_MYSQL_USER=lab LAB_MYSQL_PORT=3306
read -rs -p 'MySQL password ' LAB_MYSQL_PASSWORD
export LAB_MYSQL_PASSWORD
python3 labs/mysql/isolation.py
python3 labs/mysql/pagination.py
python3 labs/mysql_reads.py
python3 labs/mysql_deadlock.py
python3 labs/mysql_plan.py
unset LAB_MYSQL_PASSWORD
```

| 程序 | 可以复核的结果 |
| --- | --- |
| isolation.py | RU 读到未提交的 9，RC 和 RR 读到 2。串行化阻止写入。缺失键插入只在 RR 被拦截，保存点恢复到 6 |
| pagination.py | 同一时间戳下保留 8，新行插入后复合游标不重复 9 |
| mysql_reads.py | RR 为 2、2、1，RC 为 2、1、1。两次条件扣减影响 1、0 行 |
| mysql_deadlock.py | 两个反向转账，一个提交，一个 1213，余额排序为 90、110 |
| mysql_plan.py | 对比两个强制索引的实际计划，核对排序结果。具体耗时随环境变化 |

## 双实例复制与崩溃恢复

另需 Bash、OpenSSL 和可运行 Linux 容器的 Docker。无需本地数据库账号。

```bash
bash labs/mysql/topology.sh
```

脚本新建独立的内部网络和两台 mysql:8.4，不发布端口，不挂载宿主机数据路径。只对本次创建的源容器发送 SIGKILL，退出时清理容器和匿名卷。不要把命令改为已有实例。复制账号限定复制权限并要求加密传输，临时网络未配置生产环境需要的证书身份校验。

两个空实例从应用建库前的文件位点开始复制。先等初始化完成，再暂停应用线程，证明副本读到 2 且等待超时。恢复后 GTID 等待成功并读到 1。最后在源端写入未提交的 99，确认事务活动后终止进程并重启，校验库存仍为 1，已提交 GTID 仍存在。此处模拟进程退出，未模拟磁盘断电或两阶段提交中间的特定故障点。
