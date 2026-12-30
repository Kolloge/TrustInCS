# Java 并发实验

使用 JDK 21，从仓库根目录执行 `sh labs/juc/run.sh`。也可逐个运行下表命令。脚本不连接网络，不需要 Maven 或外部库。每个 Java 进程使用显式断言检查预期状态，失败时退出码非零。实验中的超时用于防止测试卡住，耗时、窃取数与重试数不可当作性能基准。

[专题路线](../../docs/java/concurrent/juc/map.md)

| 源码 | 单独运行 | 文章 |
| --- | --- | --- |
| [Publication](Publication.java) | `java labs/juc/Publication.java` | [volatile 与 happens-before：发布配置为什么有效？](../../docs/java/concurrent/juc/jmm.md) |
| [Atomics](Atomics.java) | `java labs/juc/Atomics.java` | [CAS、ABA 与 LongAdder：库存和计数器为何要分开？](../../docs/java/concurrent/juc/cas.md) |
| [Monitor](Monitor.java) | `java labs/juc/Monitor.java` | [synchronized：从字节码到 HotSpot 监视器](../../docs/java/concurrent/juc/monitor.md) |
| [Parking](Parking.java) | `java labs/juc/Parking.java` | [LockSupport：先唤醒再阻塞会丢信号吗？](../../docs/java/concurrent/juc/park.md) |
| [Gate](Gate.java) | `java labs/juc/Gate.java` | [AQS 源码：排队、唤醒、取消与共享传播](../../docs/java/concurrent/juc/aqs.md) |
| [Conditions](Conditions.java) | `java labs/juc/Conditions.java` | [ReentrantLock 与 Condition：公平、重入和两条队列](../../docs/java/concurrent/juc/condition.md) |
| [ReadWrite](ReadWrite.java) | `java labs/juc/ReadWrite.java` | [读写锁与 StampedLock：升级、降级和乐观读回退](../../docs/java/concurrent/juc/rw.md) |
| [Coordination](Coordination.java) | `java labs/juc/Coordination.java` | [CountDownLatch、Semaphore、CyclicBarrier 与 Phaser](../../docs/java/concurrent/juc/sync.md) |
| [Queues](Queues.java) | `java labs/juc/Queues.java` | [阻塞队列：环形数组、双锁链表与零容量交接](../../docs/java/concurrent/juc/queues.md) |
| [Pool](Pool.java) | `java labs/juc/Pool.java` | [ThreadPoolExecutor：从 execute 到拒绝与关闭](../../docs/java/concurrent/juc/pool.md) |
| [Stages](Stages.java) | `java labs/juc/Stages.java` | [CompletableFuture：完成栈、异常传播与超时副作用](../../docs/java/concurrent/juc/future.md) |
| [Stealing](Stealing.java) | `java labs/juc/Stealing.java` | [ForkJoinPool：双端队列、工作窃取与任务粒度](../../docs/java/concurrent/juc/fork.md) |
| [Timers](Timers.java) | `java labs/juc/Timers.java` | [ScheduledThreadPoolExecutor：周期漂移、异常与取消](../../docs/java/concurrent/juc/timer.md) |
| [Starvation](Starvation.java) | `java labs/juc/Starvation.java` | [实战：池里有任务，为什么所有线程都在等？](../../docs/java/concurrent/juc/starve.md) |
| [Deadlock](Deadlock.java) | `java labs/juc/Deadlock.java` | [死锁检测与恢复](../../docs/java/concurrent/juc/deadlock.md) |
