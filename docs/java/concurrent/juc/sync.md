# CountDownLatch、Semaphore、CyclicBarrier 与 Phaser

订单批处理有四个不同的等待问题。初始化要等三个组件完成，出站请求最多并发八个，每轮计算必须等所有分片到达，部分分片完成后还要退出后续轮次。选型取决于谁改变状态、状态能否复用和失败如何传播。

![CountDownLatch、Semaphore、CyclicBarrier 与 Phaser](../../../figures/juc-sync.svg)

## 同样基于 AQS，计数方向却不同

CountDownLatch 的 Sync 以剩余次数作为 state。tryAcquireShared 只在计数为零时允许通过，不会消耗次数。tryReleaseShared 在 CAS 将计数减到零时才报告触发传播，已经为零时再次 countDown 没有效果。工作线程通常在 finally 中 countDown，同时用另一个渠道保存异常。所有任务结束不能证明所有任务成功。

Semaphore 的 state 表示可用许可。获取要计算剩余量，若不足则失败，足够时尝试 CAS 扣除。release 可以由另一线程调用，许可没有互斥锁那样的所有者约束。错误地多释放一次会扩大容量。将 acquire 放在 try 之前，或者只在确实取得许可时进入 finally。

### 为什么有两个许可仍可能排队？

公平信号量中，队首请求三个许可而当前只有两个，后面仅需一个的请求也可能被挡住。无等待的 tryAcquire 可以绕开公平排队。根据请求规模分池或调节批次，比只增大最大许可数更有针对性。计数还限制不了单位时间内的请求总量，短任务可以快速归还并重新获取。

## CyclicBarrier 的一代如何破损？

在 dowait 中跟踪 ReentrantLock、trip 条件与 Generation。每个到达者先减少 count，最后到达者取得下标 0，执行可选 barrier action，然后启动下一代。其他参与者被唤醒后要判断自己所属的 Generation 是否已改变。

若有参与者在等待时超时，触发者收到 TimeoutException，当前代其他等待者可收到 BrokenBarrierException。reset 会影响现有等待者，必须先确定旧一轮的任务如何退出。若线程池只有两个工作线程，却提交三名参与者都去等三方屏障，第三人可能永远得不到执行机会。

## Phaser 的动态参与者

Phaser 把阶段编号、注册方数和未到达方数编码进一个 long。关注 doRegister、doArrive 和 internalAwaitAdvance。arriveAndDeregister 同时减少本阶段未到达数与今后参与者总数。只调用 arrive 并不会使任务退出下一轮。默认 onAdvance 在参与方清零时终止。

在仓库根目录使用 JDK 21 运行 [Coordination.java](../../../../labs/juc/Coordination.java)。

```sh
java labs/juc/Coordination.java
```

实验分别检查倒计时归零后无法重置、许可正确归还、两方屏障只有一人到达时整代破损、重置后两个到达下标相加为 1。Phaser 从两方变为一方，余下者单独推进一个阶段再退出。把注销改成普通 arrive 并直接开始下一轮，会留下一个无人履行的承诺。演练时使用带超时的等待和独立清理路径。

## 对照源码

OpenJDK 21 GA · [CountDownLatch](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/CountDownLatch.java) · [Semaphore](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/Semaphore.java) · [CyclicBarrier](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/CyclicBarrier.java) · [Phaser](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/Phaser.java)

---

[并发专题](map.md) · [知识库首页](../../../../README.md)
