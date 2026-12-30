# AQS 源码：排队、唤醒、取消与共享传播

一扇只开一次的门，起初关闭，打开后所有等待者都能通过，后来的线程也无须等待。只用一个 volatile boolean 容易表达状态，却还要解决谁来排队、超时如何退出、开门发生在 park 前怎么办。AbstractQueuedSynchronizer 把这些通用步骤与具体的准入规则分开。

## 哪些字段能决定线程通过？

| 字段 | 作用 | 不应据此推断 |
| --- | --- | --- |
| state | volatile int，供子类定义同步状态 | 非零一定表示锁被占用 |
| head、tail | 延迟建立的同步队列两端 | 队首等待者必然已经持锁 |
| prev、next | 队列前后链接 | 两个方向在任意瞬间都完整 |
| waiter、status | 等待线程和等待、取消等标记 | 每个节点都对应一个正在阻塞的线程 |
| exclusiveOwnerThread | 独占子类可维护的所有者 | 共享许可必然有唯一归属 |

独占获取用 tryAcquire 的布尔结果。共享获取用 tryAcquireShared 的符号表达结果，负值失败，零表示成功但没有剩余共享能力，正值表示其他获取也可能成功。以该约定理解返回值，再看具体版本怎样传播唤醒。不要把返回值直接当成所有同步器的剩余资源数。

![AQS 源码：排队、唤醒、取消与共享传播](../../../figures/juc-aqs.svg)

## 从 acquire 的局部变量读队列

以 OpenJDK 21 为基线，在包含 Node、shared、interruptible、timed 参数的内部 acquire 方法设置断点。观察 node、pred、first 和 head。

1. 尚未排队或前驱为 head 时，线程有机会调用子类的尝试方法。能否插队还取决于子类是否检查前驱。队列具有先后关系，获取策略仍可允许新到线程竞争。
2. 失败后初始化头节点并构造独占或共享节点。入队时先记录 prev，再尝试 CAS 更新 tail，成功后补上前驱的 next。若 CAS 失败，当前节点要重新选取队尾。链接不是一次整体原子更新。
3. 发现前驱状态为负时进入 cleanQueue，修复取消节点附近的链接。前驱正在成为头节点时也可能暂时重试。只有确认排位和状态后才能决定是否阻塞。
4. 获取成功且已经排到首位时，当前节点成为新的 head，清理旧链接和 waiter。共享模式还会调用 signalNextIfShared，让相邻共享节点有机会继续尝试。

### 手工展开一次排队与取消

设 H 是当前头节点，W1、W2、W3 按顺序排队。下面只画稳定状态，省略 CAS 失败后的重试。

```text
t0   H ⇄ W1 ⇄ W2 ⇄ W3       资源仍被占用
t1   H ⇄ W1 ⇄ W2× ⇄ W3      W2 超时，标记取消
t2   H ⇄ W1 ⇄ W3            修复前驱与后继连接
t3   W1(head) ⇄ W3          W1 获得资源，原 H 脱离
```

在 cancelAcquire 中，先清除等待线程引用、标记取消，再根据节点位置发起清理。cleanQueue 从队尾向前观察相邻节点，发现不稳定的链接时可能重试。跳过取消节点时既要处理它处于队尾的情况，也要处理已有有效后继的情况。若修复发生在头附近，还可能需要通知新的有效后继。上图不能作为一步一条机器指令的执行记录。

此时若 W1 是独占获取者，W3 通常要等下一次完全释放；若 W1 是已打开的共享门上的等待者，W3 可以继续通过。共享与独占的差异落在成功后的传播和子类准入条件上。

## 为什么登记 WAITING 之后还要再转一圈？

JDK 21 的 WAITING 是 1，COND 是 2，CANCELLED 使用符号位。早期版本常见的前驱 SIGNAL 叙述无法原样套进这里。使用下面的两种交错检查协议。

| 释放发生的时刻 | 等待方如何避免永久睡眠 |
| --- | --- |
| 登记 WAITING 之前 | 登记后再循环，重新检查是否轮到自己以及资源是否可用 |
| 登记之后、park 之前 | signalNext 清除等待标记并 unpark，许可可供随后一次 park 消费 |

被唤醒只是一次重试机会。非公平模式下资源可能已被其他线程拿走；计时等待还要按原截止时间计算剩余预算。无条件在唤醒后返回成功会破坏互斥性。

## 共享释放不需要遍历全队列

Gate 只允许 state 从 0 变成 1，tryReleaseShared 用 CAS 保证恰好一次转换，releaseShared 成功时触发对后继的通知。共享节点成为新 head 时继续传播。即使下一位被唤醒，仍需自己调用 tryAcquireShared。若换成只有一个许可的 Semaphore，后来的线程可能再次失败。

在仓库根目录使用 JDK 21 运行 [Gate.java](../../../../labs/juc/Gate.java)。

```sh
java labs/juc/Gate.java
```

实验先让一次等待超时，再启动三个共享等待者。观察队列后开门，连续调用两次 open 验证只有一次成功，最后让新来的线程以零等待预算进入。getQueueLength 是估计值，实验中只在无释放、无主动取消的受控阶段用于观测，业务程序不能靠它来决定是否加锁。

### 改成独占锁时还缺什么？

如果把门改成一次只能一个线程进入，就要定义持有者、非法释放、重入与最终释放。支持 Condition 时，还要实现 isHeldExclusively，并确保 release(savedState) 能完全释放、随后按原状态重新获取。简单把共享方法改成独占方法不能得到完整的可重入锁。接着看 [ReentrantLock 的实现](condition.md)。

## 对照源码

OpenJDK 21 GA · [AbstractQueuedSynchronizer](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/locks/AbstractQueuedSynchronizer.java) · [AbstractOwnableSynchronizer](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/locks/AbstractOwnableSynchronizer.java) · [CountDownLatch](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/CountDownLatch.java) · [Semaphore](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/Semaphore.java)

---

[并发专题](map.md) · [知识库首页](../../../../README.md)
