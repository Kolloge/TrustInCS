# ReentrantLock 与 Condition：公平、重入和两条队列

线程 A 连续获得同一把锁两次，随后在 Condition 上等待。若只释放一次，线程 B 就无法进入修改条件。若返回时只恢复一次，A 在 finally 中第二次 unlock 就会失败。实验把这两个边界同时放进一条执行路径。

## 公平检查发生在哪里？

在 ReentrantLock.Sync.lock 处开始跟踪。JDK 21 先执行 initialTryLock，未成功时再调用 AQS.acquire。NonfairSync 可以对空闲状态直接做 CAS。FairSync 首次获取会先看 hasQueuedThreads，排队重试时的 tryAcquire 使用 hasQueuedPredecessors。当前所有者的重入走持有计数增加路径。

| 调用 | 等待方式 | 公平锁上的注意点 |
| --- | --- | --- |
| lock() | 等到获取，内部可记录中断并在之后恢复 | 公平不保证调度顺序 |
| lockInterruptibly() | 可因中断放弃 | 已被中断的调用要先处理异常 |
| tryLock() | 立即尝试 | 即使是公平锁也可插队 |
| tryLock(0, unit) | 不提供正等待预算，检查中断 | 按公平策略尝试 |

unlock 调用 release。tryRelease 先检查是否由当前所有者释放，减少计数。直到计数归零才清除所有者并报告完全释放。非最终释放不会让下一位接管锁。锁的实际所有权不能靠 isLocked 这个瞬时观察值决定。

![ReentrantLock 与 Condition：公平、重入和两条队列](../../../figures/juc-condition.svg)

## 同一个节点怎样从条件队列进入同步队列？

1. 线程 A 持锁，在 while 中判断 slot 为空。ConditionObject.enableWait 把节点标为 COND 与 WAITING，按 nextWaiter 串入当前条件队列，保存状态 2 并完全释放。
2. 线程 B 拿到锁后写入 slot，再 signal。doSignal 从条件队列取出有效节点，清除条件标志并移到 AQS 同步队列。此时 B 仍持锁，A 不能退出 await。
3. B 释放后，A 按保存的状态重新获取锁。恢复为 2 后才回到业务代码。此时其他消费者可能已取走数据，所以必须重新检查谓词。

一个锁可以拥有多个条件队列。例如有界缓冲区把 notEmpty 和 notFull 分开，生产者只需要唤醒等待可读的消费者。每个条件队列仍共享同一个锁和同步队列。signalAll 会增加重新竞争者数量，不会让所有线程同时持锁。

## 超时与中断也要先重新拿锁

awaitNanos 返回剩余时间的估计值。每轮重新传入完整超时会在多次唤醒后无限延长总预算。等待条件被取消时也要重新获取锁，所以条件等待时间到期不代表方法能在该时刻立即返回。

在无参 await 中对照中断与 signal 的竞争。中断先成功取消条件等待时，线程重新取得锁后抛 InterruptedException。若节点已由 signal 转移，中断可能改为在重新获得锁后恢复标志。调用者不能把任何一次返回都当成条件成立。

在仓库根目录使用 JDK 21 运行 [Conditions.java](../../../../labs/juc/Conditions.java)。

```sh
java labs/juc/Conditions.java
```

实验在锁内调用 hasWaiters，验证发信号之前存在条件等待者，之后该条件队列已经为空，但 Future 尚未完成。最终读取 42 并核对重入计数。如果把 slot 的写入移到锁外，通知与谓词的关联会失去保护。若模拟多个消费者，可先用 [ArrayBlockingQueue 的双条件设计](queues.md) 做对照。

## 对照源码

OpenJDK 21 GA · [ReentrantLock](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/locks/ReentrantLock.java) · [AbstractQueuedSynchronizer](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/locks/AbstractQueuedSynchronizer.java) · [Condition](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/locks/Condition.java)

---

[并发专题](map.md) · [知识库首页](../../../../README.md)
