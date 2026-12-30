# 实战：池里有任务，为什么所有线程都在等？

线上现象是 CPU 不高、队列里有两个任务、两个工作线程都在等待 Future。线程转储没有报告监视器死锁。把等待关系画出来就能看到，真正形成环的是执行容量。

![实战：池里有任务，为什么所有线程都在等？](../../../figures/juc-starve.svg)

## 让两个父任务同时占满池

在仓库根目录使用 JDK 21 运行 [Starvation.java](../../../../labs/juc/Starvation.java)。

```sh
java labs/juc/Starvation.java
```

线程池核心和最大线程数均为 2，队列容量也为 2。CyclicBarrier 保证两个父任务都已开始，之后每人提交一个返回 21 的子任务，再在父任务中调用有时限的 get。子任务提交全部成功，但没有空闲工作者。

两个父任务各自超时后先报告到达，再等待测试线程放行。这一额外门闩用于固定观测窗口，避免第一个超时的父任务提前释放线程，让另一个子任务侥幸执行。观测点应见两个排队子任务，两个父任务最终都返回实验哨兵 -1。移除保护超时会让测试无法自行结束，不要在共享服务中这样尝试。

## 画出完整的等待图

```text
父 A 持有工作槽 1 → 等子 A → 子 A 需要一个空闲槽
父 B 持有工作槽 2 → 等子 B → 子 B 需要一个空闲槽
可用工作槽 = 0
```

锁检测器可以识别部分监视器或可拥有同步器之间的环，但不一定知道某个 Future 必须由哪个执行器来完成。线程数达到上限也不能单独证明饥饿。还要核实这些等待者与排队任务属于同一个依赖链。

### 如何在真实进程中取证

1. 隔几秒抓取多份 `jcmd PID Thread.print -l`，比较同一批工作线程是否长期停在 FutureTask.awaitDone、CompletableFuture.join 或队列获取处。带时限的等待可能显示 TIMED_WAITING。
2. 同时记录 poolSize、activeCount、队列长度、completedTaskCount 的增量和最老任务等待时间。activeCount 是近似值，执行着父任务的线程即使在等待也可能被计为活跃。
3. 用任务 ID 关联提交者、目标执行器和被等待的任务。若线程只是在 getTask 等待新任务且队列为空，那是空闲池。若子任务早已发出数据库请求，应继续查连接池和锁等待。

## 修复时消除哪条边？

实验后半段在相同容量下直接提交两项计算，通过 thenCombine 合并，等待最终结果的是池外的主线程。工作者执行完单个任务即可归还容量，结果为 42。关键变化是移除了占着工作槽等待同池子任务的依赖。

扩大池容量只能抬高触发阈值。分池能隔离资源，但若两个池又互相等待，仍可能形成新环。对超时的子任务还要明确取消策略，Future.get(timeout) 超时不会自动从队列移除任务。需要对已经发生的外部写入做 [幂等处理](../../../distributed/replay.md)。

## 对照源码

OpenJDK 21 GA · [ThreadPoolExecutor](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/ThreadPoolExecutor.java) · [FutureTask](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/FutureTask.java) · [CompletableFuture](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/CompletableFuture.java)

---

[并发专题](map.md) · [知识库首页](../../../../README.md)
