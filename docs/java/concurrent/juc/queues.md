# 阻塞队列：环形数组、双锁链表与零容量交接

生产者遇到慢消费者时有四种选择：失败、等待、限时等待或不断积压。队列不仅影响吞吐，还决定过载由谁承担。先读接口返回值，再检查具体实现怎样同步。

| 场景 | 立即报告失败 | 抛出异常 | 等到可用 | 限时等待 |
| --- | --- | --- | --- | --- |
| 放入 | offer 返回 false | add | put | offer(e,t,unit) |
| 取出 | poll 返回 null | remove | take | poll(t,unit) |

![阻塞队列：环形数组、双锁链表与零容量交接](../../../figures/juc-queues.svg)

## ArrayBlockingQueue 为什么有两条条件队列？

items 数组由 putIndex 和 takeIndex 环形推进，count 区分指针相同时究竟是满还是空。一把 ReentrantLock 保护三个状态。put 在 while 中等 notFull，enqueue 写入数组、推进写指针、增加 count，再通知 notEmpty。dequeue 清空槽位以解除引用，推进读指针后通知 notFull。

手算容量 2 的队列。放 A、B 后两个指针都为 0，count=2。取出 A 再放 C，内存布局是 [C,B]，下一个元素仍然是 B。不要通过打印底层数组推断消费顺序。

## LinkedBlockingQueue 为什么还需要 AtomicInteger？

putLock 保护尾部链接，takeLock 保护头部移除。两边可以并发操作，必须通过共享 count 协调可见元素数。put 中 getAndIncrement 返回旧计数。旧值为 0 代表刚从空变成非空，需要向消费者一侧发通知；若仍有空间，还可以继续通知等待生产者。take 的满到非满转换与此对称。

两把锁并不意味着所有操作都能并行。遍历或移除指定元素等路径可能需要同时协调两端。未提供容量时默认上限为 Integer.MAX_VALUE，实际可能先耗尽堆。容量 10000 若每个任务保留一份 256 KiB 请求体，仅载荷就约 2.44 GiB。

## 直接交接和可缓冲传递

SynchronousQueue 不存放供以后消费的元素。没有接收者时立即 offer 会失败。公平模式倾向先等待者，非公平模式不提供这样的顺序保证。对照版本时要注意，OpenJDK 21 GA 中可以搜索 TransferStack 和 TransferQueue；本机 Corretto 21.0.9 的 src.zip 中可看到 Transferer 继承 LinkedTransferQueue，并使用 xfer 与 xferLifo。以实际安装版本为准。

LinkedTransferQueue 的 put 可以留下数据，tryTransfer 则要求已有可匹配的接收者，失败时不会留下这个元素。transfer 的返回意味着完成交接，不能据此认定消费者业务已经提交。

在仓库根目录使用 JDK 21 运行 [Queues.java](../../../../labs/juc/Queues.java)。

```sh
java labs/juc/Queues.java
```

实验先填满一个容量为 1 的队列，限时 offer 失败后取走原元素，再提交成功。第二段使用两个带超时的端点完成直接交接。最后检查无人接收的 tryTransfer 和普通 put 对队列状态的不同影响。线程池使用的是非阻塞 offer，继续看 [execute 的扩容条件](pool.md)。

## 对照源码

OpenJDK 21 GA · [ArrayBlockingQueue](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/ArrayBlockingQueue.java) · [LinkedBlockingQueue](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/LinkedBlockingQueue.java) · [SynchronousQueue](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/SynchronousQueue.java) · [LinkedTransferQueue](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/LinkedTransferQueue.java)

---

[并发专题](map.md) · [知识库首页](../../../../README.md)
