# TrustInCS

从 Java 源码到分布式系统，沿着一次请求理解数据如何变化、故障在哪里发生，以及怎样验证判断。

## 从一个问题开始

| 问题 | 阅读路线 |
| --- | --- |
| 刚扣完库存，为什么还能读到旧值？ | [MySQL 源码](docs/database/MySQL/source/map.md) → [读视图](docs/database/MySQL/source/view.md) → [副本追平](docs/database/MySQL/source/gtid.md) |
| 分配量相同，暂停为何变长？ | [HotSpot 源码](docs/java/jvm/source/map.md) → [G1 疏散](docs/java/jvm/source/g1.md) → [JFR 复盘](docs/java/jvm/source/tuning.md) |
| Bean 为什么出现循环依赖？ | [Spring 源码专题](docs/java/spring/source/map.md) → [三级缓存](docs/java/spring/source/cycle.md) → [提前代理](docs/java/spring/source/early.md) |
| 为什么 catch 之后仍然回滚？ | [传播实验](docs/java/spring/source/propagation.md) → [回滚规则](docs/java/spring/source/rollback.md) → [下单实战](docs/java/spring/source/order-flow.md) |
| 控制器没执行，请求怎么就失败了？ | [MVC 分派](docs/java/spring/source/dispatch.md) → [请求绑定](docs/java/spring/source/binding.md) → [异常解析](docs/java/spring/source/exception.md) |
| 为什么没有创建默认 Bean？ | [Boot 启动](docs/java/spring/source/launch.md) → [自动配置发现](docs/java/spring/source/imports.md) → [条件报告](docs/java/spring/source/conditions.md) |
| 为什么唤醒后还要排队？ | [并发专题](docs/java/concurrent/juc/map.md) → [AQS](docs/java/concurrent/juc/aqs.md) → [条件队列](docs/java/concurrent/juc/condition.md) |
| 队列有任务却没吞吐？ | [线程池](docs/java/concurrent/juc/pool.md) → [线程饥饿](docs/java/concurrent/juc/starve.md) → [异步编排](docs/java/concurrent/juc/future.md) |
| 为什么内部调用没开启事务？ | [Bean 生命周期](docs/java/spring/basics/spring-base-one.md) → [事务代理实验](docs/java/spring/interview/spring-interview-one.md) |
| 同一事务为何先读到 2 再读到 1？ | [双会话实验](docs/database/MySQL/MySQL-base-one.md) → [提交与恢复](docs/database/MySQL/MySQL-log-one.md) |
| Redis 多写一个字节会怎样？ | [编码转换](docs/midware/cache/redis/redis-base.md) → [版本回填](docs/midware/cache/redis/redis-qa.md) |
| RocketMQ 扩容后哪些队列易主？ | [存储路径](docs/midware/mq/rocketmq/rocketmq-base.md) → [队列分配](docs/midware/mq/rocketmq/rocketmq-practice.md) → [重复消费](docs/midware/mq/rocketmq/rocketmq-interview.md) |
| HashMap 何时会树化？ | [桶结构实验](labs/Buckets.java) → [树化流程图](docs/java/util/map/java-util-map-hashmap-code.md) → [并发加载时序](docs/java/util/map/java-util-map-concurrenthashmap-code.md) |
| 消息确认丢失会怎样？ | [事务架构图](docs/cases/order.md) → [故障注入](docs/distributed/replay.md) → [双库实验](labs/outbox.py) |
| 怎样验证检索效果？ | [检索架构](docs/ai/rag.md) → [排名评测](docs/ai/evaluation.md) → [工具权限](docs/ai/agent.md) |
| 两个线程为什么只加了一次？ | [复现实验](labs/Counter.java) → [ConcurrentHashMap](docs/java/util/map/java-util-map-concurrenthashmap-code.md) → [Map 问答](docs/java/util/map/java-util-map-interview.md) |
| 接口变慢是 GC 引起的吗？ | [对象生命周期](docs/java/jvm/java-jvm-runtime-area.md) → [回收算法](docs/java/jvm/java-jvm-gc-detail.md) → [日志实验](docs/java/jvm/java-jvm-tuning.md) |
| 支付成功后库存为什么不对？ | [订单案例](docs/cases/order.md) → [重复消费](docs/midware/mq/rocketmq/rocketmq-interview.md) → [缓存竞态](docs/midware/cache/redis/redis-qa.md) |
| 虚拟线程越多越好吗？ | [容量实验](docs/modern-java/virtual.md) → [截止时间](docs/modern-java/scope.md) → [流量演练](docs/operations/incident.md) |
| AI 引用了错误文档？ | [检索诊断](docs/ai/rag.md) → [工具权限](docs/ai/agent.md) → [离线评分](docs/ai/evaluation.md) |

## 本地验证

[实验指南](labs/README.md) 包含 Spring 代理、GC、MySQL、Redis 和 RocketMQ 实验的环境准备与验收条件。

在仓库根目录使用 JDK 21 运行 `java labs/Counter.java`。两个虚拟线程先读后写得到 split=1，使用 merge 得到 atomic=2。虚拟线程用于创建任务，决定结果的是屏障和更新方式。参见 [JEP 444](https://openjdk.org/jeps/444)。

## 专题目录

早期笔记保留原有版本背景。Netflix 组件与部分旧版终端输出供历史项目参考。新增 JVM 实验以 HotSpot 21 为基准。

### MySQL 与 InnoDB 源码

- [MySQL 源码路线：库存从 2 变成 1，谁能看见](docs/database/MySQL/source/map.md)
- [InnoDB 写路径：条件扣减如何防止超卖](docs/database/MySQL/source/engine.md)
- [Buffer Pool：命中内存后为什么仍会等待](docs/database/MySQL/source/buffer.md)
- [B+ 树查找：从根页到二级索引回表](docs/database/MySQL/source/tree.md)
- [页分裂与主键设计：随机写的成本落在哪](docs/database/MySQL/source/split.md)
- [MVCC 与 ReadView：逐个判断事务版本可见性](docs/database/MySQL/source/view.md)
- [四种隔离级别：快照读、当前读与幻读](docs/database/MySQL/source/isolation.md)
- [Undo log：从回滚指针重建历史版本](docs/database/MySQL/source/undo.md)
- [Purge 与长事务：提交后历史为何仍增长](docs/database/MySQL/source/purge.md)
- [记录锁、间隙锁与 Next-Key：空结果为何挡住插入](docs/database/MySQL/source/locks.md)
- [死锁检测：从等待图到完整事务重试](docs/database/MySQL/source/deadlock.md)
- [Redo log 与 WAL：提交时究竟等什么](docs/database/MySQL/source/redo.md)
- [检查点与崩溃恢复：已提交的 1 和未提交的 99](docs/database/MySQL/source/recovery.md)
- [Binlog 事件：一条 UPDATE 在日志里长什么样](docs/database/MySQL/source/binlog.md)
- [两阶段提交与组提交：怎样协调 redo 和 binlog](docs/database/MySQL/source/commit.md)
- [主从复制：从 binlog 到 relay log 与并行应用](docs/database/MySQL/source/replication.md)
- [GTID 等待：如何实现写后读一致性](docs/database/MySQL/source/gtid.md)
- [联合索引与范围优化：等值、区间和有序输出](docs/database/MySQL/source/optimizer.md)
- [EXPLAIN ANALYZE 实战：读取 1000 行还是 20 行](docs/database/MySQL/source/plan.md)
- [深分页：复合游标如何避免重复与漏单](docs/database/MySQL/source/pagination.md)
- [MySQL 基础](docs/database/MySQL/MySQL-base-one.md)
- [InnoDB redo log 与 binlog](docs/database/MySQL/MySQL-log-one.md)

### JVM 与 HotSpot 源码

- [HotSpot 源码路线：一次分配如何变成暂停](docs/java/jvm/source/map.md)
- [运行时内存：堆、栈、元空间与 RSS 的四本账](docs/java/jvm/source/memory.md)
- [Java 内存模型：从 volatile 发布到 C2 内存屏障](docs/java/jvm/source/jmm.md)
- [类加载：同名字节码为什么无法赋值](docs/java/jvm/source/loader.md)
- [类初始化：并发等待、递归与失败记忆](docs/java/jvm/source/init.md)
- [对象创建：从 new 到 TLAB 退役与慢路径](docs/java/jvm/source/allocation.md)
- [GC Roots：引用链、弱引用与最后一次使用](docs/java/jvm/source/roots.md)
- [标记、复制与整理：用一张对象图推导回收成本](docs/java/jvm/source/algorithms.md)
- [G1 疏散：Region、记忆集与跨区引用](docs/java/jvm/source/g1.md)
- [G1 并发标记：SATB 怎样保护被删除的边](docs/java/jvm/source/mark.md)
- [G1 调度：IHOP、Mixed 与大对象分配](docs/java/jvm/source/policy.md)
- [分代 ZGC：染色指针、读屏障与写屏障](docs/java/jvm/source/zgc.md)
- [ZGC 并发重定位：暂停很短为何仍有分配等待](docs/java/jvm/source/relocate.md)
- [分层编译：从调用计数到 OSR 和反优化](docs/java/jvm/source/jit.md)
- [逃逸分析：50 万个 Pair 为什么分配了零字节](docs/java/jvm/source/escape.md)
- [安全点：把一次停顿拆成到达、操作与退出](docs/java/jvm/source/safepoint.md)
- [调优实战：固定分配总量，复盘 G1、ZGC 与 JFR](docs/java/jvm/source/tuning.md)
- [从存活对象看标记、复制与整理](docs/java/jvm/java-jvm-gc-detail.md)
- [JDK 21 的垃圾收集器怎么选](docs/java/jvm/java-jvm-gc-normal.md)
- [JVM 问答 · 如何排除错误假设](docs/java/jvm/java-jvm-interview.md)
- [一次方法调用里的栈、堆与方法区](docs/java/jvm/java-jvm-runtime-area.md)
- [用 GC 日志验证延迟假设](docs/java/jvm/java-jvm-tuning.md)

### Spring 源码分析

- [Spring 源码分析：从容器启动到订单提交](docs/java/spring/source/map.md)
- [IoC 启动：refresh 何时把定义变成单例？](docs/java/spring/source/refresh.md)
- [配置类增强：两个 @Bean 方法为何返回不同对象？](docs/java/spring/source/config.md)
- [依赖注入：从 DependencyDescriptor 到候选消歧](docs/java/spring/source/inject.md)
- [FactoryBean：一个名字怎样指向工厂和产品？](docs/java/spring/source/factory.md)
- [Bean 生命周期：从构造、注入到销毁回调](docs/java/spring/source/lifecycle.md)
- [三级缓存与循环依赖：沿 A → B → A 推演对象状态](docs/java/spring/source/cycle.md)
- [提前代理：如何保证注入对象和最终 Bean 是同一引用？](docs/java/spring/source/early.md)
- [AOP 代理选择：JDK、CGLIB、final 与自调用](docs/java/spring/source/proxy.md)
- [Advisor 与拦截器链：proceed 如何控制调用和异常？](docs/java/spring/source/chain.md)
- [事务调用链：代理如何把 JDBC 连接绑定到当前线程？](docs/java/spring/source/transaction.md)
- [七种事务传播：物理事务、挂起、保存点与最终行集](docs/java/spring/source/propagation.md)
- [事务失效排查：从代理边界到异常规则](docs/java/spring/source/rollback.md)
- [DispatcherServlet：映射、适配与拦截器逆序回调](docs/java/spring/source/dispatch.md)
- [MVC 参数解析与响应协商：400、405、406、415 从哪来？](docs/java/spring/source/binding.md)
- [异常解析链：为什么参数错误被错误地返回成 422？](docs/java/spring/source/exception.md)
- [异步 MVC：Callable 返回之后的第二次分派](docs/java/spring/source/async.md)
- [SpringApplication.run：命令行配置、Runner 与就绪事件](docs/java/spring/source/launch.md)
- [Boot 自动配置：从 imports 文件追到 BeanDefinition](docs/java/spring/source/imports.md)
- [条件装配与属性绑定：退让、缺类和启动失败](docs/java/spring/source/conditions.md)
- [贯通实战：从 POST /buy 到回滚后的订单表](docs/java/spring/source/order-flow.md)

### Java 并发编程

- [Java 并发编程：从共享状态到任务调度](docs/java/concurrent/juc/map.md)
- [volatile 与 happens-before：发布配置为什么有效？](docs/java/concurrent/juc/jmm.md)
- [CAS、ABA 与 LongAdder：库存和计数器为何要分开？](docs/java/concurrent/juc/cas.md)
- [synchronized：从字节码到 HotSpot 监视器](docs/java/concurrent/juc/monitor.md)
- [LockSupport：先唤醒再阻塞会丢信号吗？](docs/java/concurrent/juc/park.md)
- [AQS 源码：排队、唤醒、取消与共享传播](docs/java/concurrent/juc/aqs.md)
- [ReentrantLock 与 Condition：公平、重入和两条队列](docs/java/concurrent/juc/condition.md)
- [读写锁与 StampedLock：升级、降级和乐观读回退](docs/java/concurrent/juc/rw.md)
- [锁竞争排查：构造死锁、采集证据与中断恢复](docs/java/concurrent/juc/deadlock.md)
- [CountDownLatch、Semaphore、CyclicBarrier 与 Phaser](docs/java/concurrent/juc/sync.md)
- [阻塞队列：环形数组、双锁链表与零容量交接](docs/java/concurrent/juc/queues.md)
- [ThreadPoolExecutor：从 execute 到拒绝与关闭](docs/java/concurrent/juc/pool.md)
- [CompletableFuture：完成栈、异常传播与超时副作用](docs/java/concurrent/juc/future.md)
- [ForkJoinPool：双端队列、工作窃取与任务粒度](docs/java/concurrent/juc/fork.md)
- [ScheduledThreadPoolExecutor：周期漂移、异常与取消](docs/java/concurrent/juc/timer.md)
- [实战：池里有任务，为什么所有线程都在等？](docs/java/concurrent/juc/starve.md)

### 现代 Java

- [虚拟线程能保护数据库吗？](docs/modern-java/virtual.md)
- [结构化并发中的截止时间和失败传播](docs/modern-java/scope.md)

### 分布式系统

- [三个副本为什么仍会读到旧数据？](docs/distributed/quorum.md)
- [事件回放、事务边界与补偿](docs/distributed/replay.md)

### AI 工程

- [RAG 检索失败和生成错误怎么区分？](docs/ai/rag.md)
- [把订单排查 Agent 限制在只读范围](docs/ai/agent.md)
- [离线评测与线上可观测性](docs/ai/evaluation.md)

### 生产实践

- [慢 SQL 的证据链与索引实验](docs/operations/sql.md)
- [堆占用上涨时如何证明对象被错误保留](docs/operations/memory.md)
- [流量突增时的限流、止损与复盘](docs/operations/incident.md)

### 系统设计实战

- [订单已付款，为什么库存没扣？](docs/cases/order.md)

### Java 与 Spring

- [Java 基础知识点](docs/java/basics/java-base-one.md)
- [ThreadLocal 原理分析](docs/java/concurrent/thread/java-thread-threadlocal.md)
- [Spring 注解相关知识点-PostConstruct分析](docs/java/spring/basics/spring-annotation-postconstruct.md)
- [Spring 基础知识点](docs/java/spring/basics/spring-base-one.md)
- [SpringBoot 相关知识点](docs/java/spring/basics/springboot-code-one.md)
- [Spring 相关面经](docs/java/spring/interview/spring-interview-one.md)
- [ArrayList源码解析](docs/java/util/list/java-util-list-arraylist-code.md)
- [ArrayList 快速失败机制分析及经典问题回顾](docs/java/util/list/java-util-list-arraylist-ff.md)
- [CopyOnWriteArrayList 的快照边界](docs/java/util/list/java-util-list-copyonwritearraylist-code.md)
- [List 问答 · 删除、视图和快照](docs/java/util/list/java-util-list-interview.md)
- [ConcurrentHashMap 的单键原子性](docs/java/util/map/java-util-map-concurrenthashmap-code.md)
- [HashMap源码解析](docs/java/util/map/java-util-map-hashmap-code.md)
- [Map 问答 · 键、空值与并发初始化](docs/java/util/map/java-util-map-interview.md)

### 中间件

- [Redis相关基础](docs/midware/cache/redis/redis-base.md)
- [缓存旁路更新为何仍会读到旧值](docs/midware/cache/redis/redis-qa.md)
- [Apollo相关基础](docs/midware/cc/apollo/apollo-base.md)
- [RocketMQ相关基础](docs/midware/mq/rocketmq/rocketmq-base.md)
- [消费成功后为什么还会重复扣款](docs/midware/mq/rocketmq/rocketmq-interview.md)
- [RocketMQ最佳实践](docs/midware/mq/rocketmq/rocketmq-practice.md)
- [ZooKeeper 临时顺序节点与锁失效](docs/midware/rc/zookeeper/zookeeper-base.md)
- [商品标题的全文检索与精确筛选](docs/midware/se/elasticsearch/elasticsearch-base.md)
- [Elasticsearch集群相关内容](docs/midware/se/elasticsearch/elasticsearch-cluster.md)

### 微服务与容器

- [Docker基础概念](docs/microservice/container/docker/docker-base-one.md)
- [Docker基础操作](docs/microservice/container/docker/docker-base-two.md)
- [Docker快速安装](docs/microservice/container/docker/docker-install-one.md)
- [Dubbo 调用超时后发生了什么](docs/microservice/rpc/dubbo/dubbo-base-one.md)
- [ServiceMesh概念及理论](docs/microservice/servicemesh/base/servicemesh-base-one.md)
- [Istio 灰度流量如何到达新版本](docs/microservice/servicemesh/istio/servicemesh-istio.md)
- [Eureka基础原理及应用](docs/microservice/springcloud/netflix/springcloud-netflix-eureka.md)
- [从 Feign 接口追踪一次 HTTP 调用](docs/microservice/springcloud/netflix/springcloud-netflix-feign.md)
- [Netflix-Ribbon基础原理及应用](docs/microservice/springcloud/netflix/springcloud-netflix-ribbon.md)
- [SpringCloud-Gateway基础原理及应用](docs/microservice/springcloud/self/springcloud-gateway.md)
- [SpringCloud-OpenFeign基础原理及应用](docs/microservice/springcloud/self/springcloud-openfeign.md)

### 设计模式与领域建模

- [DDD 领域驱动设计](docs/designandstandard/DDD/designMode-DDD-one.md)
- [用一个订单接口理解三类设计模式](docs/designandstandard/designpattern/about/designpattern-about-total.md)
- [责任链的短路与副作用](docs/designandstandard/designpattern/behavioral/designpattern-behavioral-corpattern.md)
- [简单工厂与工厂方法的区别](docs/designandstandard/designpattern/creational/designpattern-creational-factorypattern.md)
- [适配器如何处理单位与精度](docs/designandstandard/designpattern/structural/designpattern-structural-adapterpattern.md)

### Git

- [Git 基础操作](docs/git/basics/git-base-op-one.md)
- [Git 修改提交用户账户及名称](docs/git/basics/git-change-user.md)

### 项目管理

- [敏捷宣言](docs/pm/scrum/pm-scrum-agilemannifesto.md)

## 维护

新增文章时写明适用版本、复现方法和结论边界，在专题目录添加相对链接。提交前运行 `python3 scripts/check.py` 检查收录情况和本地链接。

使用 Node.js 22、Python 3.12 和 JDK 21。执行 `npm ci --ignore-scripts`、`npm run build`，再运行 `python3 -m http.server 8000 --directory site --bind 127.0.0.1`，浏览器打开 http://127.0.0.1:8000/ 。站点由本页目录生成，全文检索在浏览器本地执行。

[自动化流程](.github/workflows/pages.yml) 在拉取请求中运行检查，main 更新后通过 GitHub Actions 发布 Pages。首次发布需在 Settings → Pages 选择 GitHub Actions。
