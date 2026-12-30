# CopyOnWriteArrayList 的快照边界

## 快照存活多久，旧数组就一定存活多久吗？

沿 [OpenJDK 21 的 COWIterator](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/CopyOnWriteArrayList.java) 查看 snapshot 字段。迭代器创建时抓取当前数组，clear 发布新数组。只要旧迭代器仍然可达并持有快照，旧数组及其元素就可能继续占用内存。即使游标走到末尾，迭代器对象本身也可能被业务缓存。

Retention 的最后一段先创建迭代器，再清空列表，断言旧迭代器仍返回 B。把 B 换成 StringBuilder，在创建迭代器后追加字符，旧快照也能看到元素内部的修改。两组实验分别观察引用序列和引用对象，能排除深拷贝的误解。

若监听器列表经常整批刷新，比较逐个 add 和一次 addAll 的分配量，同时检查是否有长时间持有的旧迭代器。

在仓库根目录运行 [实验源码](../../../../labs/Retention.java)。环境依赖见 [实验指南](../../../../labs/README.md)。

```sh
java labs/Retention.java
```

继续阅读 [List 问答 · 删除、视图和快照](java-util-list-interview.md)。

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
