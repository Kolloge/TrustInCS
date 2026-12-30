# List 问答 · 删除、视图和快照

## 为何切出十条数据仍可能保留整张大表？

假设十万个对象放在一个 ArrayList 中，分页结果保存 `rows.subList(0,10)`。在 OpenJDK 21 中，SubList 保留 root 和范围信息。即使原局部变量已离开作用域，视图仍能让根列表和底层元素数组保持可达。

在 jshell 创建 rows 后连续执行以下步骤。

```java
var rows = new ArrayList<>(List.of("A","B","C"));
var view = rows.subList(0, 2);
var copy = new ArrayList<>(view);
rows.set(0, "X");
System.out.println(view); // [X, B]
System.out.println(copy); // [A, B]
```

set 只替换引用，避免了结构修改导致的未定义行为。若元素本身可变，复制外层列表后还要明确是否允许共享。长期缓存小分页时，检查堆转储中的 SubList.root 路径，再决定是否复制。

继续阅读 [ArrayList源码解析](java-util-list-arraylist-code.md)。

## remove(1) 删除谁？

对 `new ArrayList<>(List.of(1, 2, 3))` 调用 `remove(1)` 会删除下标 1 的元素 2。若要删除值 1，调用 `remove(Integer.valueOf(1))`。两者分别匹配索引和对象重载。

## subList 能当独立分页结果吗？

它是原列表的视图。对视图 clear 会影响原列表，绕过视图对原列表做结构修改后，视图行为未定义。需要独立的外层结构时用 `new ArrayList<>(view)`，元素仍然共享。

## 遍历时如何过滤？

可变 ArrayList 可用 removeIf。CopyOnWriteArrayList 的快照迭代器不支持 remove。不要依赖并发修改异常来保证业务正确性，见 [快速失败案例](java-util-list-arraylist-ff.md)。

---

[返回 TrustInCS 目录](../../../../README.md)
