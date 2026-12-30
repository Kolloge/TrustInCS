# 锁竞争排查：构造死锁、采集证据与中断恢复

两个方向相反的转账都先锁转出账户，再锁转入账户。第一笔转账拿到 A，第二笔拿到 B，只要两者在释放之前都需要另一把锁，就会出现一个等待环。把两把锁都换成公平锁也无法改变资源依赖关系。

![锁竞争排查：构造死锁、采集证据与中断恢复](../../../figures/juc-deadlock.svg)

## 用屏障控制交错，不靠 sleep 猜时机

实验为两个账户各建一把 ReentrantLock。两条平台线程获得第一把锁后在同一 CyclicBarrier 会合。只有双方都持有第一把锁，才允许调用第二把锁的 lockInterruptibly。屏障只负责安排交错；循环依赖形成时，线程已经离开屏障。

在仓库根目录使用 JDK 21 运行 [Deadlock.java](../../../../labs/juc/Deadlock.java)。

```sh
java labs/juc/Deadlock.java
```

```text
A-to-B waits for B-to-A
B-to-A waits for A-to-B
cycle removed; both locks released
```

主线程不参与任何账户加锁。它在有限时间内调用 [ThreadMXBean.findDeadlockedThreads](https://docs.oracle.com/en/java/javase/21/docs/api/java.management/java/lang/management/ThreadMXBean.html)，核对环中包含实验的两个线程 ID，再读取 ThreadInfo 的所有者名称。只调用 findMonitorDeadlockedThreads 会漏掉这里的可拥有同步器。实验使用平台线程，不能把 JDK 21 里这组检测 API 的覆盖面直接推广到虚拟线程。

## 为什么这次能从死锁恢复？

沿 ReentrantLock.Sync.lockInterruptibly 进入 acquireInterruptibly。获取失败后，AQS 在可中断模式下等待。中断发生时会取消获取并抛 InterruptedException。线程仍持有此前获得的第一把锁，所以必须在外层 finally 中释放它。只有第二次获取成功才会进入内层 try/finally，避免错误释放他人的锁。

主线程中断两个工作线程后等待结束。一方先释放时，另一方也可能抢在中断前拿到第二把锁。验收检查两条线程都已结束、两把锁均空闲，不要求恰好出现两次异常。这个实验没有修改余额。业务中断发生在写入之后时，必须另外处理已完成的修改。

## 修正顺序比反复超时更重要

给每个账户配置唯一、不可变的排序键。两次转账都先按较小 ID 获取锁，再按较大 ID 获取锁。若每条等待边都从小键指向大键，就不可能沿严格递增的键形成环。相同账户应提前返回或走单锁路径。不要用可能碰撞的普通 hashCode 代替唯一编号。

改成统一顺序时必须删除第一次获取后的测试屏障，否则第二条线程连第一把锁都拿不到，第一条线程会一直等屏障。若还有外部回调或隐含锁，排序证明只覆盖已纳入协议的资源。

## 自旋、阻塞和活锁怎样区分？

| 现象 | 应核对的证据 | 处理方向 |
| --- | --- | --- |
| 两条线程分别等待对方持有的锁 | ThreadInfo 中能闭合的所有权链 | 统一顺序、减少嵌套 |
| tryLock 失败后立即释放并同步重试 | CPU 有消耗，成功提交数不前进 | 打破对称并限制重试预算 |
| 单个线程长期没有获得资源 | 其他线程持续完成，个体等待分位异常 | 检查插队、临界区时长和调度 |
| 父任务占满工作线程，子任务排队 | 栈停在 Future.get，池内没有空闲容量 | [消除同池同步依赖](starve.md) |

Thread.onSpinWait 不能释放持有中的锁，退避也无法证明循环依赖消失。不要把强行停止线程当成常规恢复手段。

## 对照源码

OpenJDK 21 GA · [ReentrantLock](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/locks/ReentrantLock.java) · [AbstractQueuedSynchronizer](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/locks/AbstractQueuedSynchronizer.java)

---

[并发专题](map.md) · [知识库首页](../../../../README.md)
