# GC Roots：引用链、弱引用与最后一次使用

缓存使用 WeakReference，为什么值仍然不消失？先画一条旁路。只要某个线程池排队任务的闭包捕获了同一个值，缓存中的弱边就无法决定这个值的寿命。

![架构图 · 线程帧与句柄、静态字段、JNI 强全局引用、强可达对象图、特殊引用处理、待回收对象](../../../figures/jvm-roots.svg)

## 扫描根之后还要处理特殊边

[HotSpot 21 · gc/shared/referenceProcessor.cpp 第 182 行](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/hotspot/share/gc/shared/referenceProcessor.cpp#L182) · `ReferenceProcessor::process_discovered_references`

从线程栈的有效引用槽、JNI 句柄和存活类的静态引用出发，沿强引用闭包标记。两个节点互相引用但没有来自根的路径，追踪式收集器仍可判定它们不可达。弱引用包装器本身可以强可达，referent 字段却需要特殊处理。ReferenceProcessor 对发现的引用分阶段工作，保留策略和清理动作随软、弱、终结与虚引用而异。

弱引用 get 返回非空时，应把结果保存为局部强引用再使用。连续两次 get 之间可以发生清除。显式 clear 不会自动入队，ReferenceQueue 的通知与清除也不要求在同一时刻完成。涉及本地资源时，即便方法尚未返回，优化器也可能判定包装对象已无后续用途。必要时在 finally 中使用 reachabilityFence 保护到最后一次本地调用之后。

## 模拟一个后台任务泄漏

```text
路径一    缓存 → WeakReference ⇢ 订单
路径二    工作线程 → 任务队列 → lambda → 订单
路径三    订单 → 明细数组 → 图片字节
```

清理路径一后，路径二仍可支配整个明细列表。尝试把任务参数缩小为订单号，再看队列深度相同时的 retained size。如果数量降了，但单个任务持有的字节数没有变化，应把收益归给消费速度而非引用结构。

## 把确定行为和 GC 时机分开测试

在仓库根目录运行 [实验脚本](../../../../labs/jvm/run.sh) `sh labs/jvm/run.sh`，进入首行打印的目录后执行以下命令。

```sh
java Probe roots
javap -c -p Probe | grep -E 'WeakReference|reachabilityFence'
```

实验在 value 仍受保护时清空弱边，验证包装器返回 null。它没有证明发生了 GC。要查真实滞留，先在相同负载阶段比较两份直方图，再查堆快照中排除弱边后的 Path to GC Roots。实例很多但 retained size 小时，优先追踪真正支配共享数据的对象。

[实验源码](../../../../labs/jvm/Probe.java) · [环境与验收条件](../../../../labs/jvm/README.md)

[返回 HotSpot 源码路线](map.md)
