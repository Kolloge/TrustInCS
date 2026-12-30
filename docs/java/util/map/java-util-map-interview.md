# Map 问答 · 键、空值与并发初始化

## 键发生变化后，为什么同一个引用也找不到？

HashMap 节点缓存插入时的散列值。查找时先根据当前键重新计算散列，再在目标桶中比较节点的散列与键。即使对象标识相同，也可能走错桶。

```java
var key = new ArrayList<>(List.of(1));
var map = new HashMap<List<Integer>, String>();
map.put(key, "order");
key.set(0, 2);
System.out.println(map.size()); // 1
System.out.println(map.get(key)); // 常见 OpenJDK 实现返回 null
```

这里违反了键在映射期间保持相等性稳定的约定，结果不能视作可移植契约。将 put 参数改为 List.copyOf(key)，再用 List.of(1) 查询，原始业务标识可以被重新定位。若列表元素也是可变对象，仍需把参与相等判断的字段转成不可变值。

继续阅读 [HashMap源码解析](java-util-map-hashmap-code.md)。

## 键还在遍历结果中，为什么 get 找不到？

若键参与 hashCode 的字段在插入后改变，查找可能走到另一个桶。用不可变字段构造键。如果 record 包含可变列表，也要防止列表内容改变。

## get 返回 null 能说明键不存在吗？

HashMap 允许 null 值，需要用 containsKey 区分。ConcurrentHashMap 禁止 null 键和值，但本次读取缺失并不保证下一刻仍然缺失。

## computeIfAbsent 能保证只调用一次远程服务吗？

对 ConcurrentHashMap，一次调用中缺失键的计算和安装是原子的。返回 null、抛异常或后续删除都可能导致再次计算。保持计算短小，远端副作用需要独立的幂等机制。

[延伸阅读](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ConcurrentHashMap.html)

---

[返回 TrustInCS 目录](../../../../README.md)
