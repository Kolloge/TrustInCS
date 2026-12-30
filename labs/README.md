# 实验环境与运行边界

[MySQL 8.4 实验指南](mysql/README.md) · 隔离级别、分页、死锁、复制与恢复

[HotSpot 21 实验指南](jvm/README.md) · 类加载、分配、编译与收集器对照

所有命令从仓库根目录执行。Java 使用 JDK 21，Python 使用 3.12。示例使用测试数据，数据库实验只连接本机临时实例。没有本地服务时，可查看 [Actions 的 integrations 日志](https://github.com/Kolloge/TrustInCS/actions) 和 [服务配置](../.github/workflows/pages.yml)。

## Spring 源码分析

[Spring 源码实验室](spring/README.md) 包含 29 个测试方法。覆盖容器生命周期、提前代理、事务传播与回滚、MVC 分派和 Boot 自动配置。执行 `mvn -B -f labs/spring/pom.xml clean test`。

## Java 并发编程

[15 个独立实验](juc/README.md) 覆盖内存可见性、AQS、锁、队列和线程池。用 JDK 21 执行 `sh labs/juc/run.sh`。

## Java 与框架

```sh
java labs/Retention.java
sh labs/gc.sh
sh labs/framework/run.sh
```

前两项只需要 JDK 和 POSIX shell。第三项还需 Maven 3.9 和 Maven Central 访问能力，使用 [固定版本依赖](framework/pom.xml)。它依次运行 [Spring 初始化](framework/Lifecycle.java) 、[事务代理](framework/Transactions.java) 与 [RocketMQ 分配策略](framework/Allocation.java) 和 [消费位点](framework/Offsets.java)，不连接外部消息服务。运行时不要把历史版本依赖引入生产应用。

## MySQL 与 Redis

有 Docker 的本地环境可用下列命令创建临时服务，使用未占用的端口。示例口令仅用于本机临时容器。若存在同名容器，先换名称，结束时仅清理自己启动的实例。

```sh
docker run --name trust-mysql --rm -d -p 127.0.0.1:13306:3306 -e MYSQL_RANDOM_ROOT_PASSWORD=yes -e MYSQL_DATABASE=trust_lab -e MYSQL_USER=lab -e MYSQL_PASSWORD=disposable-lab mysql:8.4
docker run --name trust-redis --rm -d -p 127.0.0.1:16379:6379 redis:7.2.5
python3 -m venv /tmp/trust-lab-env
. /tmp/trust-lab-env/bin/activate
python3 -m pip install -r labs/requirements.txt
docker exec trust-mysql mysqladmin ping -h 127.0.0.1
```

等待 MySQL 初始化完成并返回 mysqld is alive，再执行以下命令。MySQL 会主动制造两次行锁超时和一次双行死锁，Redis 会写入随机前缀的键并在结束时清理。

```sh
LAB_MYSQL_USER=lab LAB_MYSQL_PASSWORD=disposable-lab LAB_MYSQL_PORT=13306 python3 labs/mysql_reads.py
LAB_MYSQL_USER=lab LAB_MYSQL_PASSWORD=disposable-lab LAB_MYSQL_PORT=13306 python3 labs/mysql_plan.py
LAB_MYSQL_USER=lab LAB_MYSQL_PASSWORD=disposable-lab LAB_MYSQL_PORT=13306 python3 labs/mysql_deadlock.py
LAB_REDIS_PORT=16379 python3 labs/redis_fill.py
docker stop trust-mysql trust-redis
deactivate
```

预期 RR 得到 2、2、1，RC 得到 2、1、1。Redis 默认配置下编码从 listpack 变为 hashtable，版本回填返回 0、1、1、0。脚本依赖断言，请勿使用 Python 的优化模式。

## 其他独立实验

| 命令 | 验证点 |
| --- | --- |
| `java --enable-preview --source 21 labs/Scope.java` | JDK 21 预览 API，必需任务失败时同级任务收到中断 |
| `python3 labs/shipping.py` | 规则短路、计费单位与外部调用次数 |
| `python3 labs/routing.py` | 虚拟时钟下的两层重试、候选列表和剩余预算 |
| `sh labs/git-lab.sh` | 临时仓库中的暂存快照和两次提交署名 |

脚本中的延迟与服务响应为确定性测试输入。路由实验没有建立网络连接。MySQL 计划对照使用一万行临时数据，断言两条查询返回的有序页面一致，耗时随环境变化。
