# Java 并发编程：从共享状态到任务调度

订单服务在压力下出现了三个症状。最后一件商品卖了两次，缓存刷新后偶尔读到旧配置，线程池里还有任务却没有订单完成。给订单方法加一把大锁能掩盖部分竞态，也可能让原本独立的请求互相阻塞。先写出需要保证的性质，再选择原语。

![Java 并发编程：从共享状态到任务调度](../../../figures/juc-map.svg)

图中三种同步器都通过内部 Sync 子类复用 AQS。ReentrantLock 关注所有者与重入次数，Semaphore 关注剩余许可，CountDownLatch 关注尚未到达的次数。synchronized 经由 JVM 监视器实现；StampedLock 维护自己的状态和队列，不能把所有锁都归到 AQS 下面。

## 三条排查路线

| 现象 | 先构造反例 | 再读实现 | 如何验收 |
| --- | --- | --- | --- |
| 两人都买到最后一件 | 分开读与写，强制同时读旧值 | [volatile](jmm.md) → [CAS 与 ABA](cas.md) | 成功数加剩余数始终等于初始库存 |
| 收到通知后还在等 | 通知者继续持锁 | [监视器](monitor.md) → [park](park.md) → [AQS](aqs.md) → [Condition](condition.md) | 只有谓词成立且重新持锁时继续 |
| 线程池有队列却没吞吐 | 两个父任务占满工作线程 | [队列](queues.md) → [线程池](pool.md) → [饥饿排查](starve.md) | 超时后资源释放，正常流量恢复 |

### 四种容易混在一起的保证

**可见性**回答读线程依据什么看到写入。**原子性**回答并发更新能否被拆开。**进展性**回答还有没有线程能继续。**容量约束**回答系统允许多少任务同时占用资源。例如 AtomicInteger 能让一次库存扣减有明确的生效点，却不能保证每个买家都能在有限次数内竞争成功，更无法替代跨库事务。

## 选型时先找不变量

| 不变量 | 首选实验 | 容易遗漏的边界 |
| --- | --- | --- |
| 两个字段来自同一版本 | [读写锁与乐观读](rw.md) | 验证失败要重读所有字段 |
| 最多四个请求访问下游 | [Semaphore 等协调器](sync.md) | 获取失败不能归还许可 |
| 所有任务结束后再汇总 | [CompletableFuture](future.md) | 聚合完成和取消底层任务是不同动作 |
| 大数组分段运算 | [ForkJoinPool](fork.md) | 任务太细，调度成本占主导 |
| 每轮结束后休息一段时间 | [定时线程池](timer.md) | 周期任务异常后可能永远不再运行 |

## 把同步协议放回真实容器

- [锁顺序与死锁](deadlock.md) 对照 [线程池饥饿](starve.md)，分别画出锁所有权和执行容量依赖。
- [ConcurrentHashMap](../../util/map/java-util-map-concurrenthashmap-code.md) 展示 CAS、桶锁与占位节点如何共同完成单键加载。
- [CopyOnWriteArrayList](../../util/list/java-util-list-copyonwritearraylist-code.md) 展示快照读取和数组复制，适合练习区分结构安全与元素安全。
- [ThreadLocal](../thread/java-thread-threadlocal.md) 与 [虚拟线程](../../../modern-java/virtual.md) 讨论线程复用、上下文隔离和下游连接容量。

## 先跑再读

```sh
java -version
sh labs/juc/run.sh
```

[实验目录](../../../../labs/juc/README.md) 只依赖 JDK 21 与 POSIX shell。Windows 下也可按每篇命令用 Java 源文件模式运行。脚本先编译到临时目录，再逐个启动独立进程。每个实验检查明确的结果。CAS 重试数、任务窃取数和唤醒次序随运行变化，不能写成固定答案。

建议第一轮只读输出，第二轮在文章标出的源码入口设断点，第三轮改变一个参数或移除一个保护条件。暂停调试时可适当扩大实验里的超时。实验为了稳定复现而引入屏障，这些同步操作本身也建立内存顺序，不能拿带额外屏障的结果推导无同步程序的所有行为。

### 版本约定

文章链接固定到 OpenJDK 21 GA，实验也在 Corretto 21.0.9 上核对。JUC 是 java.util.concurrent 及相关子包的简称。JLS 规定语言语义，JDK 类库实现同步协议，HotSpot 把它们映射到运行时与具体处理器。调试时优先打开本机 JDK 的 lib/src.zip，核对源码和运行版本。

---

[知识库首页](../../../../README.md)
