# CopyOnWriteArrayList 的快照边界

## 监听器注销后为什么还收到通知？

OpenJDK 21 的写操作如 add 在锁内复制数组，写入新元素后发布新数组。迭代器保留创建时的数组引用。按以下顺序执行，无需多个线程就能看到差异。

```java
var listeners = new java.util.concurrent.CopyOnWriteArrayList<>(java.util.List.of("A","B"));
var batch = listeners.iterator();
listeners.remove("B");
batch.forEachRemaining(System.out::println); // A、B
System.out.println(listeners);              // [A]
```

快照固定的是引用序列。元素内部的可变状态仍可被修改。慢迭代器还可能延长旧数组和已删除元素的生命周期。

## 选型

适合订阅变化少、遍历多的监听器列表。连续添加一万次会反复复制，能批量提交时优先 addAll。若注销返回后必须禁止回调，还要协调正在执行的回调与注销操作。

[延伸阅读](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/CopyOnWriteArrayList.java)

---

[返回 TrustInCS 目录](../../../../README.md)
