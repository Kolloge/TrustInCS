# ForkJoinPool：双端队列、工作窃取与任务粒度

把 [0, 1048576) 内的整数相加。串行循环很简单，分治的价值在于观察任务怎样进入不同的工作队列。只靠总耗时很难分清收益来自并行执行，还是 JIT 预热和机器当前负载。

![ForkJoinPool：双端队列、工作窃取与任务粒度](../../../figures/juc-fork.svg)

## 从 pool.invoke 到工作线程自己的队列

外部线程调用 pool.invoke 进入提交路径。工作线程运行根任务后，fork 子任务通常将它放到当前池的工作队列。注意在普通线程直接调用 task.fork 与在指定池的任务内部调用，目标池可能不同。实验先把根任务交给明确创建的池。

在 ForkJoinPool.WorkQueue 中观察 base、top 和 array。默认模式下所有者通常从 top 端取最近压入的任务，其他工作线程通过 scan 尝试从另一端取得较早的任务。队列只剩一个元素时两端可能竞争同一槽位，实现必须确保只有一方成功取走。配置 asyncMode 时本地调度策略有差异。

## 为什么只 fork 左边？

```java
left.fork();
long rightValue = right.compute();
return rightValue + left.join();
```

当前线程立即深入右半边，左半边留给其他空闲工作者。如果没有其他线程拿走它，join 路径仍有机会帮助执行。若先 fork 再立即 join 左边，右边还没有机会运行，可能减少有效并行度。依赖必须保持无环，互相 join 不能靠窃取解决。

## 实验：阈值改变了多少任务？

在仓库根目录使用 JDK 21 运行 [Stealing.java](../../../../labs/juc/Stealing.java)。

```sh
java labs/juc/Stealing.java
```

输入长度是 2 的幂，阈值分别为 1024、16384。两者恰好整除每一级的对半拆分，叶子数分别为 1024 和 64。一棵每个内节点都恰有两个孩子的树共有 2L−1 个节点，因此分别构造 2047 和 127 个任务对象。直接 compute 的节点也算对象，不都需要进入队列。

用 long 在乘法前提升类型，校验结果等于 n(n−1)/2。LongAdder 统计叶子总数，getStealCount 仅作观测。窃取数是估计量，调度、计算成本与竞争都会改变结果。实验中的计数、装箱和启动池本身会影响耗时，不宜拿它比较算法性能。

## 阻塞怎样耗尽计算并行度？

若每个叶子都同步等待数据库，四个工作者可能一起离开计算路径。阅读 managedBlock 和 tryCompensate，池在可识别的阻塞中可以尝试补偿，但普通阻塞调用不保证获得补偿，也不能为下游创建连接。将 CPU 分治和远程 I/O 分开调度，远程访问再用 [独立许可](sync.md) 限流。

## 对照源码

OpenJDK 21 GA · [ForkJoinPool](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/ForkJoinPool.java) · [ForkJoinTask](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/ForkJoinTask.java) · [RecursiveTask](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/RecursiveTask.java)

---

[并发专题](map.md) · [知识库首页](../../../../README.md)
