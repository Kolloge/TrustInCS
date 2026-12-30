# ConcurrentHashMap 的单键原子性

## 跟踪一次 putVal

读 OpenJDK 21 源码时先找三个分支。空桶尝试 CAS 安装节点，遇到 MOVED 帮助扩容，普通非空链表桶在桶头上同步并重新确认桶头后更新。不同键可能碰撞到同一桶，慢操作仍会拖住其他更新。

## 为什么计数会丢？

两个线程都读到 7，各自写回 8。get 和 put 各自安全，组合起来仍少了一次更新。使用 `counts.merge(key, 1, Integer::sum)` 将计算和更新合在一次单键操作中。

在仓库根目录运行 `java labs/Counter.java`。屏障强制两个读操作都发生在写入之前，所以无需靠反复压测碰运气。单键原子更新也无法保证两个账户之间的转账原子性。

[延伸阅读](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/ConcurrentHashMap.java)

---

[返回 TrustInCS 目录](../../../../README.md)
