# ScheduledThreadPoolExecutor：周期漂移、异常与取消

每 100 ms 触发一次采样，第一轮实际运行 180 ms。下一轮是立刻启动，还是再等 100 ms？先确认业务想维持计划节奏，还是想让两次执行之间始终有冷却时间。

## 两条更新公式

在 ScheduledFutureTask.setNextRunTime 中，正 period 表示固定频率，下一次以原计划时刻为基准累加；负 period 表示固定延迟，下一次从当前结束时间计算。一次性任务 period 为零。内部相对时间使用单调时间源，不宜拿墙上时钟跳变解释每次延迟。

| 策略 | 首轮从 0 开始，180 结束 | 第二轮耗时 30 | 第三轮最早开始 |
| --- | --- | --- | --- |
| fixedRate，周期 100 | 第二次计划 100，实际最早 180 | 210 结束 | 计划 200 已过，最早 210 |
| fixedDelay，间隔 100 | 第二次最早 280 | 310 结束 | 最早 410 |

同一周期任务不会因为到期积压而并发执行自己。两个不同的任务实例不共享这个保证。若调度回调只是把工作交到另一线程池，回调结束并不代表业务结束，下游仍可能重叠。

![ScheduledThreadPoolExecutor：周期漂移、异常与取消](../../../figures/juc-timer.svg)

## 到期队列怎样减少无效等待？

DelayedWorkQueue 通过堆维护最早到期元素，比较触发时间，相同时参考序号。take 中观察 leader 与 available。一个等待者承担对队首剩余时间的定时等待，其他线程可以在条件上等待。更早任务入队成为新队首时，需要使原来的等待安排失效并通知等待者重新判断。到期只表示可以运行，未必存在空闲工作线程。

这个执行器使用无界延迟队列，盲目调大 maximumPoolSize 通常不会增加消费能力。先确认核心工作线程是否被慢任务占满，再决定拆分调度与执行。

## 实验：第二次异常以后为什么不再触发？

在仓库根目录使用 JDK 21 运行 [Timers.java](../../../../labs/juc/Timers.java)。

```sh
java labs/juc/Timers.java
```

程序先安排一个一天后执行的任务，启用 removeOnCancelPolicy 并立即取消，检查队列空。然后每 10 ms 运行一次，第二次主动抛出 IllegalStateException。FutureTask.runAndReset 失败后无法进入下一轮重排，定时 Future 异常完成。get 得到 ExecutionException，计数为 2。

默认取消策略下，已取消的长延迟任务可能在队列中保留到到期。诊断时区分节点滞留与业务对象仍被引用。周期任务没有异常时，直接 get 会一直等到任务终止，监控不能通过无期限阻塞来判断健康。记录上次开始、上次成功、连续失败和实际开始减计划时刻的差值。

## 对照源码

OpenJDK 21 GA · [ScheduledThreadPoolExecutor](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/ScheduledThreadPoolExecutor.java) · [FutureTask](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/FutureTask.java) · [DelayQueue](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/DelayQueue.java)

---

[并发专题](map.md) · [知识库首页](../../../../README.md)
