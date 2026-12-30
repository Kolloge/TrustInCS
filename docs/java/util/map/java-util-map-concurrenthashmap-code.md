# ConcurrentHashMap 的单键原子性

## 跟踪一次 putVal

读 OpenJDK 21 源码时先找三个分支。空桶尝试 CAS 安装节点，遇到 MOVED 帮助扩容，普通非空链表桶在桶头上同步并重新确认桶头后更新。不同键可能碰撞到同一桶，慢操作仍会拖住其他更新。

## 为什么计数会丢？

两个线程都读到 7，各自写回 8。get 和 put 各自安全，组合起来仍少了一次更新。使用 `counts.merge(key, 1, Integer::sum)` 将计算和更新合在一次单键操作中。

在仓库根目录运行 `java labs/Counter.java`。屏障强制两个读操作都发生在写入之前，所以无需靠反复压测碰运气。单键原子更新也无法保证两个账户之间的转账原子性。

## computeIfAbsent 如何避免重复加载？

![空桶上两个线程的计算和发布顺序](../../../figures/compute.svg)

在 OpenJDK 21 的 computeIfAbsent 中，观察三个局部状态。

1. **空桶**。线程先锁住新建的 ReservationNode，再用 CAS 把它放入桶位。只有安装成功者才执行回调。finally 将槽位设置为普通节点或 null，避免异常把占位节点永久留在表中。
2. **遇到占位节点**。另一个写线程可能已经读到了占位节点的地址。拿到监视器时，桶位却已改变。检查 `tabAt(tab, i) == f` 可以避免在失效节点上继续更新。普通 get 不会等待加载结果，发布前可能读到 null。
3. **普通链表桶**。头节点命中有快速返回路径。缺失键可能在持有桶头监视器时计算。两个键即使不相等，也可能因为碰撞而互相等待。回调里发慢请求会扩大影响面。

## 八个调用者，究竟加载几次？

运行 [Compute.java](../../../../labs/Compute.java)。

```sh
java labs/Compute.java
```

八个虚拟线程在屏障后对同一缺失键调用 computeIfAbsent，回调返回计数器的递增值。八个 Future 都应拿到 1。屏障只控制起跑条件，不能证明调度器一定让八个线程同时进入临界区。

| 后续动作 | 累计回调次数 | 查询结果 |
| --- | --- | --- |
| 删除刚才的映射 | 1 | 缺失 |
| 回调返回 null | 2 | 缺失 |
| 回调抛异常 | 3 | 缺失 |
| 再次正常计算 | 4 | 4 |

若回调已经向外发出扣款请求，再因为读取响应超时而抛异常，下一次计算仍可能重复扣款。即使本地只允许一个加载者，跨进程重试仍要用 [业务事件号和事务去重](../../../distributed/replay.md)。

[延伸阅读](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/ConcurrentHashMap.java)

---

[返回 TrustInCS 目录](../../../../README.md)
