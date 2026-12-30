# List 问答 · 删除、视图和快照

## remove(1) 删除谁？

对 `new ArrayList<>(List.of(1, 2, 3))` 调用 `remove(1)` 会删除下标 1 的元素 2。若要删除值 1，调用 `remove(Integer.valueOf(1))`。两者分别匹配索引和对象重载。

## subList 能当独立分页结果吗？

它是原列表的视图。对视图 clear 会影响原列表，绕过视图对原列表做结构修改后，视图行为未定义。需要独立的外层结构时用 `new ArrayList<>(view)`，元素仍然共享。

## 遍历时如何过滤？

可变 ArrayList 可用 removeIf。CopyOnWriteArrayList 的快照迭代器不支持 remove。不要依赖并发修改异常来保证业务正确性，见 [快速失败案例](java-util-list-arraylist-ff.md)。

---

[返回 TrustInCS 目录](../../../../README.md)
