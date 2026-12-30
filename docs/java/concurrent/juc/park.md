# LockSupport：先唤醒再阻塞会丢信号吗？

线程刚检查完条件，发布者就发出唤醒，随后线程才真正调用 park。这个窄窗口决定了一个等待协议能否可靠工作。先把业务状态与调度许可分开：状态说明能否继续，许可决定一次 park 是否需要等待。

![LockSupport：先唤醒再阻塞会丢信号吗？](../../../figures/juc-park.svg)

## 每个线程至多保留一个许可

对已经启动的线程调用 unpark，可以让当前 park 返回，也可以为下一次 park 留下许可。连续两次 unpark 不会积累成两个可消费的令牌。需要精确计数时使用 Semaphore。线程尚未启动时不应依赖预先发送的许可。

LockSupport.park(Object blocker) 为诊断记录阻塞对象。OpenJDK 21 对平台线程进入底层 park，对虚拟线程转向虚拟线程支持代码。阅读 LockSupport 时同时查 setBlocker、getBlocker 和 unpark。阻塞对象用于解释线程正在等待什么，不保护共享变量。

## 写出不会漏掉状态变化的最小协议

```java
while (!released.get()) {
    LockSupport.park(blocker);
    if (Thread.currentThread().isInterrupted()) return;
}
// 发布者持有准确的等待线程引用
released.set(true);
LockSupport.unpark(worker);
```

上面两段分别属于等待者和发布者。若发布者先 unpark 后写状态，等待者可能消耗许可、仍读到 false 并再次阻塞，随后那次普通状态变化不会自动触发新通知。若等待者引用也由共享变量传递，还必须安全发布该引用并在登记后复查条件。AQS 把这些步骤合并到节点状态机中。

## 实验：返回原因不等于业务结果

在仓库根目录使用 JDK 21 运行 [Parking.java](../../../../labs/juc/Parking.java)。

```sh
java labs/juc/Parking.java
```

主线程在条件仍为假时连续唤醒两次，检查 result 未完成，再设置条件并通知。工作线程可能尚未 park，也可能已经多次返回。实验没有根据时间差推断确切次数，因为 park 还允许无原因返回。

末尾给当前线程设置中断状态后调用 park。它会返回，随后 Thread.interrupted 返回 true 并清除中断标记。若在循环里只调用 isInterrupted 却继续 park，持续存在的中断状态可能使循环空转。根据调用契约选择退出、抛出中断或延迟恢复标记。

## 从单等待者走向多等待者

把 worker 换成一个可覆盖的共享引用，两个等待线程先后登记时，前一个就可能永远失去通知。真正的同步器还要处理排队、节点取消、超时时间和谁有资格重试。下一步对照 [AQS 的 WAITING 协议](aqs.md)。

## 对照源码

OpenJDK 21 GA · [LockSupport](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/locks/LockSupport.java) · [Thread](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/lang/Thread.java)

---

[并发专题](map.md) · [知识库首页](../../../../README.md)
