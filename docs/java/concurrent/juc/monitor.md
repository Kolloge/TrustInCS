# synchronized：从字节码到 HotSpot 监视器

生产者设置 ready 并调用 notifyAll，消费者为什么还没有返回？这段程序故意在生产者尚未退出同步块时检查 Future。即便通知已经发出，消费者还必须重新获得同一个监视器。

![synchronized：从字节码到 HotSpot 监视器](../../../figures/juc-monitor.svg)

## 先看被锁住的是哪个对象

实例同步方法以接收者 this 为锁，静态同步方法使用声明类的 Class 对象，同步块则使用表达式求得的对象。两个单例如果由不同类加载器加载，即使类名一样，Class 对象也可能不同。换锁对象或在不同实例上同步无法保护同一个共享字段。

```sh
javac -d /tmp labs/juc/Monitor.java
javap -p -v -c -classpath /tmp Monitor
```

在 take 的方法标志找 ACC_SYNCHRONIZED。再看 publish 中对 this 的 monitorenter 和 monitorexit，以及异常表中负责释放监视器的路径。同步方法的获取和释放由 JVM 按方法标志处理，不必出现同样的字节码。参考 [JVMS 同步说明](https://docs.oracle.com/javase/specs/jvms/se21/html/jvms-2.html#jvms-2.11.10)。

## HotSpot 如何处理竞争

在 [ObjectSynchronizer::enter](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/hotspot/share/runtime/synchronizer.cpp) 中对照 LockingMode、对象头和需要膨胀时的处理。解释器和编译代码还可能先走内联快速路径，未命中这个 C++ 入口不能证明没有同步。对象头表示与快速路径随实现和版本变化，不要背一条所有对象都必经的固定升级链。

在 [ObjectMonitor](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/hotspot/share/runtime/objectMonitor.cpp) 中搜索 enter、wait、notifyAll、exit。膨胀后的监视器用 owner、递归计数、等待集合和竞争相关结构表示状态。等待条件的 WaitSet 与竞争进入的路径职责不同。通知可以让等待者获得重新竞争的资格，但它不指定下一位持锁线程。

## 实验：把通知和释放分成两个时刻

在仓库根目录使用 JDK 21 运行 [Monitor.java](../../../../labs/juc/Monitor.java)。

```sh
java labs/juc/Monitor.java
```

1. 消费者在持锁时调用 entered.countDown。主线程即使马上从 await 返回，也要等消费者执行 wait 并释放监视器才能进入 publish。
2. 生产者修改 value 和 ready，随后 notifyAll。此时断言 pending 仍未完成。这个断言只证明消费者没有从同步方法返回，不推断它是否已经被操作系统调度。
3. 退出同步块后，消费者重新加锁，再次检查 ready，最后返回 42。可见性来自同一监视器上的释放和后续获取。

wait 会释放当前对象的监视器并在返回前恢复相应持有状态，不能替你释放外层另一把锁。sleep 在同步块中不会释放任何监视器。把等待逻辑改成持锁循环 sleep，生产者就无法进入发布路径。

## 中断与等待状态

竞争 monitorenter 的线程常显示 BLOCKED。调用无时限 Object.wait 时可显示 WAITING，本实验带超时，可能显示 TIMED_WAITING。通知后也可能转为重新竞争。抓取一次快照不足以推断存在死锁。若必须在等待加锁时响应取消，比较 [ReentrantLock.lockInterruptibly](condition.md)。

## 对照源码

OpenJDK 21 GA · [Object](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/lang/Object.java)

---

[并发专题](map.md) · [知识库首页](../../../../README.md)
