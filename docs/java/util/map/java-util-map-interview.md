# Map 问答 · 键、空值与并发初始化

## 键还在遍历结果中，为什么 get 找不到？

若键参与 hashCode 的字段在插入后改变，查找可能走到另一个桶。用不可变字段构造键。如果 record 包含可变列表，也要防止列表内容改变。

## get 返回 null 能说明键不存在吗？

HashMap 允许 null 值，需要用 containsKey 区分。ConcurrentHashMap 禁止 null 键和值，但本次读取缺失并不保证下一刻仍然缺失。

## computeIfAbsent 能保证只调用一次远程服务吗？

对 ConcurrentHashMap，一次调用中缺失键的计算和安装是原子的。返回 null、抛异常或后续删除都可能导致再次计算。保持计算短小，远端副作用需要独立的幂等机制。

[延伸阅读](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ConcurrentHashMap.html)

---

[返回 TrustInCS 目录](../../../../README.md)
