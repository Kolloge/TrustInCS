# ThreadPoolExecutor：从 execute 到拒绝与关闭

设置 corePoolSize=1、maximumPoolSize=2、队列容量为 1。第一项任务很慢，第二项进入队列，第三项却先开始。这种现象与 FIFO 队列并不矛盾，因为第三项可能根本没有入队。

![ThreadPoolExecutor：从 execute 到拒绝与关闭](../../../figures/juc-pool.svg)

## 先解开 ctl 的两个字段

JDK 21 把运行状态放在 AtomicInteger ctl 的高 3 位，工作线程计数放在低 29 位。runStateOf 用掩码清除低位，workerCountOf 取低位。RUNNING 为负值，随后是 SHUTDOWN、STOP、TIDYING、TERMINATED。一个 CAS 可以基于同一份快照判断状态并预约工作线程名额。

workerCount 不等于正在执行业务的线程数。addWorker 先检查状态与数量限制、CAS 预约，再构造 Worker，在 mainLock 保护下核对状态并加入 workers，最后启动线程。若创建失败，需要回滚预约。自定义 ThreadFactory 返回 null 等失败场景也应被观测。

## execute 三条主路径与一次复查

1. 当前工作线程少于 core，尝试 addWorker(command,true)。成功后 command 是新 Worker 的 firstTask，不经过队列。即使已有空闲工作线程，也不能把判断简单改写成“都忙了才创建”。
2. 否则在 RUNNING 状态下尝试 workQueue.offer。成功后必须重读 ctl。若此时已经关闭并且任务还能移除，就调用拒绝策略；若没有工作线程，尝试 addWorker(null,false) 让队列获得消费者。
3. 不能入队时尝试 addWorker(command,false)，用 maximum 作为数量上限。仍失败就 reject。队列的 offer 是否接受直接影响扩容时机。

### 为什么成功入队还可能被拒绝？

提交线程看到 RUNNING 后，另一个线程可能在 offer 前后调用 shutdown。若只检查一次，任务可能留在没有接收能力的队列里。复查中的 remove 失败也不能简单当成拒绝，任务可能已经被工作线程取走。

## 用门闩固定饱和状态

在仓库根目录使用 JDK 21 运行 [Pool.java](../../../../labs/juc/Pool.java)。

```sh
java labs/juc/Pool.java
```

| 提交 | 当时状态 | 执行位置 |
| --- | --- | --- |
| A | 尚无工作线程 | 第一个 Worker 的 firstTask，等待放行 |
| B | 达到核心数 | 队列唯一槽位 |
| C | 队列满但未达上限 | 第二个 Worker 的 firstTask，也等待放行 |
| D | 两个 Worker 与一个槽位均占用 | AbortPolicy 抛异常 |

实验在两个慢任务都启动后确认 B 仍未完成。把队列改成容量 2 时，C 也会入队，原来等待两个启动信号的测试会超时。先把启动门闩改成 1，并据此重新设计断言。使用接近无界的 LinkedBlockingQueue 时，积压可能先引发内存压力，maximum 很难发挥作用。

## 为什么 Worker 自己还继承 AQS？

runWorker 获取 firstTask 后反复调用 getTask。Worker 的非重入独占锁标识执行中的区间，便于有序关闭时通过 tryLock 区分空闲工作线程。构造阶段以负状态阻止过早中断。getTask 根据当前数量、核心线程超时配置和池状态决定 take 或带超时的 poll。线程退出后 processWorkerExit 还会判断是否补充工作线程。

### 空闲回收与退出的竞态

假设池里已有两个工作线程，核心数为 1。getTask 判断需要限时等待时会调用工作队列的 poll，超时后下一次循环才尝试减少工作计数。判断中还要考虑队列是否为空、是否仍有其他工作者以及当前池状态。因此所谓“核心线程”不是固定身份，先创建的那条线程也可能在数量高于核心数时退出。

| 状态 | 新提交 | 队列中尚未开始的任务 | 已开始的任务 |
| --- | --- | --- | --- |
| RUNNING | 按容量准入 | 继续消费 | 运行 |
| SHUTDOWN | 拒绝 | 继续排空 | 允许完成 |
| STOP | 拒绝 | 不再主动领取，关闭调用尝试取出 | 尝试中断 |
| TIDYING | 拒绝 | 不再处理 | 工作计数已归零，执行 terminated 钩子 |
| TERMINATED | 拒绝 | 不再处理 | 钩子结束，可观察到终止 |

对照 tryTerminate：若仍需排空队列，就不能因为部分工作线程空闲而宣布终止；若还有工作者，可能先中断空闲线程，推动后续终止检查。状态检查必须在观察到实际终止之后完成，不能把 shutdown 返回当作任务结束。

### 失败究竟被谁看到？

直接 execute 的任务抛出未捕获运行时异常可能结束当前工作线程。submit 通常先包装成 FutureTask，run 会把失败保存为异常结果，调用方用 get 得到 ExecutionException。只检查 afterExecute 的 Throwable 参数容易漏掉这种失败。

拒绝时 CallerRunsPolicy 会在池尚未关闭时占用提交线程，若提交者是事件循环就可能拖慢其他请求。DiscardPolicy 可以悄悄丢掉 FutureTask，让等结果的人一直等。使用有明确错误语义的拒绝策略，并记录排队、执行、拒绝和取消四种结果。

shutdown 接受存量任务排空，shutdownNow 尝试中断正在运行的任务并返回未开始的任务。对返回的 Future 还要明确取消或补偿。中断是协作信号，无法强制撤回外部写入。

## 对照源码

OpenJDK 21 GA · [ThreadPoolExecutor](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/ThreadPoolExecutor.java) · [AbstractExecutorService](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/AbstractExecutorService.java) · [FutureTask](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/FutureTask.java)

---

[并发专题](map.md) · [知识库首页](../../../../README.md)
