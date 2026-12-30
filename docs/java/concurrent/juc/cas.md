# CAS、ABA 与 LongAdder：库存和计数器为何要分开？

库存只有 500，四个线程持续尝试购买。我们关心最后一件商品能不能只卖给一个人，也想统计有多少次竞争。前者需要在一个不可拆分的状态变化中判定成功，后者允许在所有线程结束后再汇总。

## 找到唯一的成功点

在 AtomicInteger.compareAndSet 中，JDK 21 使用 Unsafe 的 compareAndSetInt 比较指定对象字段的期望值并条件写入。程序看到 true 的这次原子修改就是成功扣减的线性化点。具体硬件可能使用不同原子指令或指令序列。只读 volatile 字段再独立调用 set 不具备相同条件。

```java
for (;;) {
    int old = stock.get();
    if (old <= 0) return false;
    if (stock.compareAndSet(old, old - 1)) return true;
}
```

旧值已失效时必须重读并重新检查条件。把 old 放在循环外会导致一直用过期期望值重试。compareAndExchange 可以返回操作实际观察到的旧值，避免失败后另做一次读取。weakCompareAndSetPlain 允许伪失败且内存语义不同，替换前需重新论证重试与发布关系。

### 为什么不要在更新函数里调用支付接口？

读 AtomicInteger.updateAndGet 的重试循环。竞争失利时，计算函数可能针对新的输入再次执行，前一次计算期间发出的网络请求却无法撤销。纯计算留在更新函数内，外部动作还要单独设计可靠投递与幂等。CAS 成功后进程也可能在发送前中断。

![CAS、ABA 与 LongAdder：库存和计数器为何要分开？](../../../figures/juc-cas.svg)

## 版本怎样识别一次来回变化？

普通 AtomicReference 比较对象引用身份。第一次观察 A 后，另一个线程依次写入 B 和最初那个 A，过期的 CAS 仍可以成功。若算法只关心当前值，这不一定有害。若线程还保存了从旧链表节点读出的 next，沿用旧 next 就可能丢掉更新。

AtomicStampedReference 把引用与整数戳放进同一个不可变 Pair，用一个引用 CAS 替换整对。读取时用 get(int[]) 一次取出匹配的两项。分别调用 getReference 和 getStamp 可能跨越一次更新。所有参与者都必须遵守推进版本的约定，版本复用或回绕会削弱判断。

## 实验：哪个输出能写成断言？

在仓库根目录使用 JDK 21 运行 [Atomics.java](../../../../labs/juc/Atomics.java)。

```sh
java labs/juc/Atomics.java
```

第一部分用 Future.get 固定 A→B→A 的顺序，普通 CAS 返回 true，带版本的 CAS 返回 false。第二部分库存归零且销售总数恰为 500。即使 retries 恰好为 0 也可以通过，线程池不保证一定发生碰撞。

## 从一个热点字段到分散计数

LongAdder.add 先尝试更新 base；出现竞争或已有分片时，按线程探针选择 Cell，失败后由 Striped64.longAccumulate 负责探针变化、初始化或扩展分片。cellsBusy 保护结构调整，不意味着每次计数都要获得同一把锁。分散热点的代价是更多内存和更贵的汇总。

sum 顺序读取 base 与各 Cell，并发修改期间它无法提供一份全局原子快照。实验先等待所有购买任务完成，再检查总数。若改成 `if (sales.sum() < 500) sales.increment()`，两个线程都可能通过同一检查。严格额度继续使用条件更新或 [Semaphore](sync.md)。

## 对照源码

OpenJDK 21 GA · [AtomicInteger](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/atomic/AtomicInteger.java) · [AtomicReference](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/atomic/AtomicReference.java) · [AtomicStampedReference](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/atomic/AtomicStampedReference.java) · [LongAdder](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/atomic/LongAdder.java) · [Striped64](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/atomic/Striped64.java)

---

[并发专题](map.md) · [知识库首页](../../../../README.md)
