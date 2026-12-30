# 读写锁与 StampedLock：升级、降级和乐观读回退

一个坐标对象满足 x 与 y 始终相等。写者从 (2,2) 改为 (3,3)。读方若刚读完 x 就遇到写入，可能在本地拼出 (2,3)。关键问题是这个组合能否被用于计算，以及谁负责发现它已经失效。

## ReentrantReadWriteLock 如何复用一个 state？

在 JDK 21 的 Sync 中，低 16 位是写重入次数，高 16 位是读持有总数。一次读获取增加 SHARED_UNIT，即 65536。两个线程各持一次读锁与同一线程重入两次，都可能产生相同的总状态。实现还要借助 firstReader、firstReaderHoldCount、缓存的 HoldCounter 与线程本地计数来校验读释放。

```text
state = 0x0002_0000    总读计数 2，写计数 0
state = 0x0001_0001    写者同时取得一次读锁
state = 0x0001_0000    释放最后一层写锁后保留读权限
```

写锁获取看 tryAcquire，读锁看 tryAcquireShared 与 fullTryAcquireShared。非公平读锁也可能在队首看起来是独占等待者时让行。这样能降低写者长期被新读者绕过的风险，却不是严格的等待上界。

### 为什么降级可行，升级可能卡住？

写者已经排除了其他修改者，可以先拿读锁再释放写锁，保护刚写好的结果直到读取完成。反过来，持有读锁时直接等待写锁，自己的读计数就阻止了独占获取。实验用立即返回的 tryLock 验证失败，避免真正挂住程序。通常要释放读锁、争取写锁，再次检查缓存是否仍然过期。

![读写锁与 StampedLock：升级、降级和乐观读回退](../../../figures/juc-rw.svg)

## StampedLock 如何检测中途写入？

乐观读返回的 stamp 不占用读锁。若有写者持锁，tryOptimisticRead 可以返回 0。JDK 21 的 validate 在加载栅栏后比较与写入版本有关的状态位，普通读锁计数变化不等价于发生了写入。

```java
long stamp = lock.tryOptimisticRead();
int a = x, b = y;
if (!lock.validate(stamp)) {
    stamp = lock.readLock();
    try { a = x; b = y; }
    finally { lock.unlockRead(stamp); }
}
return a + b;
```

先复制到局部变量，验证成功后再使用。不要在验证前访问可能因并发更新而失效的数组下标、遍历不稳定的对象图或执行扣款。验证不能撤销已经发生的副作用。所有写方都必须遵守同一把锁的写入协议。

在仓库根目录使用 JDK 21 运行 [ReadWrite.java](../../../../labs/juc/ReadWrite.java)。

```sh
java labs/juc/ReadWrite.java
```

实验把一次真实的写锁操作放在两个字段读取之间，确定性得到被丢弃的 (2,3)，回退后为 (3,3)。这是人为构造交错，不是测量失败概率。StampedLock 不提供可重入语义。tryConvertToWriteLock 失败返回 0 时要保留原读戳用于释放，不能直接覆盖它。选择前先测乐观验证失败率和回退成本。

## 对照源码

OpenJDK 21 GA · [ReentrantReadWriteLock](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/locks/ReentrantReadWriteLock.java) · [StampedLock](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/locks/StampedLock.java)

---

[并发专题](map.md) · [知识库首页](../../../../README.md)
