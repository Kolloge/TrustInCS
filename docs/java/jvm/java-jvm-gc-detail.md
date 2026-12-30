# 从存活对象看标记、复制与整理

深入阅读 · [标记、复制与整理：用一张对象图推导回收成本](source/algorithms.md)

## G1 疏散时，为什么不能只扫描新生代？

![G1 疏散时，为什么不能只扫描新生代？](../../figures/g1.svg)

假设一个已晋升的订单缓存持有刚创建的明细对象。若本次只回收年轻区，仅从年轻区内部查找引用会漏掉缓存指向明细的边。HotSpot 通过写屏障记录相关的卡，并利用记忆集等结构缩小需要扫描的范围。卡表示一片可能含相关引用的内存，不能精确等同于一个存活对象。

### 从实现对到日志

在 [G1YoungCollector](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/hotspot/share/gc/g1/g1YoungCollector.cpp) 中搜索 evacuate_initial_collection_set 和 post_evacuate_collection_set。再用 `-Xlog:gc+phases=debug` 区分根扫描、对象复制与疏散后的处理。图中是数据依赖关系，实际工作线程会交错执行扫描、转发和复制。

把 Heap 的保留槽位从 8 改为 48，记录 Object Copy 等阶段的变化。若复制耗时上升，仍需检查晋升量和 GC 工作线程数量；若目标空间不够，成功疏散的示意图不再适用，应查 Evacuation Failure 与后续 Full GC。

在仓库根目录运行 [实验源码](../../../labs/gc.sh)。环境依赖见 [实验指南](../../../labs/README.md)。

```sh
sh labs/gc.sh
```

继续阅读 [用 GC 日志验证延迟假设](java-jvm-tuning.md)。

把堆简化成八个等长格子，A、B、C 分别占两格，点表示空闲。标记从根出发沿引用遍历，若只有 A 和 C 可达，B 就可以回收。

```text
回收前    A A B B C C . .
清除后    A A . . C C . .
整理后    A A C C . . . .
```

清除后空了四格，仍放不下连续三格的对象。整理能合并空间，代价是移动对象并更新引用。复制则把存活对象搬到另一区域，源区域可以整体复用，需要预留目标空间。

## 为什么要看存活率？

同样处理 100 MB，存活 5% 和 90% 分别需要搬约 5 MB 和 90 MB 的对象数据。还要考虑扫描引用、跨区引用和线程同步。只凭回收前的占用量无法预测暂停时间。

---

[返回 TrustInCS 目录](../../../README.md)
