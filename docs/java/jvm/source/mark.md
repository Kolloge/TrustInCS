# G1 并发标记：SATB 怎样保护被删除的边

标记开始时 A 指向 B。标记线程还没扫描 A，业务线程先把 B 移到已经扫描过的 C 下，再删掉 A 到 B 的边。若只继续扫描 A，B 就会漏标。SATB 保留的是快照所需的旧值。

![时序图 · 业务线程、旧值队列、标记线程、覆盖前记录 B、消费待标记旧值、Remark 闭合存活图](../../../figures/jvm-mark.svg)

## 把同一次写拆成前后两件事

[HotSpot 21 · gc/g1/g1ConcurrentMark.cpp 第 1228 行](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/hotspot/share/gc/g1/g1ConcurrentMark.cpp#L1228) · `G1ConcurrentMark::remark`

并发标记活跃时，前置屏障在覆盖旧引用之前把符合条件的旧值加入 SATB 缓冲区。标记线程处理缓冲区时再过滤已标记和无需追踪的对象。每区 TAMS 划定标记起点对应的分配边界，该轮新分配的对象可被视为隐式存活。已失去所有引用的旧对象也可能多活一轮，形成浮动垃圾。

Concurrent Start 通常搭在年轻代暂停上，之后并发追踪。Remark 在安全点收尾，处理剩余标记工作与引用处理，再通过清理和候选选择为后续 Mixed 做准备。后置卡屏障解决跨区入边问题。前者关心被覆盖的值，后者关心写入发生的位置，不能用脏卡数量替代 SATB 队列长度。

## Remark 已调度为什么还能提前结束

```text
已中止 → 直接返回
否则 → finalize_marking
未发生标记栈溢出 → weak_refs_work → 继续清理
发生溢出 → 需要再次完成标记工作
```

重点区分 has_aborted 和 has_overflown。Full GC 可能使已经调度的 Remark 失去意义。标记溢出则表示本轮闭包还不完整，若提前处理弱引用，可能错误清掉实际可达的对象。

## 寻找一个完整周期和中断周期

在仓库根目录运行 [实验脚本](../../../../labs/jvm/run.sh) `sh labs/jvm/run.sh`，进入首行打印的目录后执行以下命令。

```sh
grep -E 'Concurrent Start|Concurrent Mark|Remark|Cleanup|Mixed|Full' g1-384.log | tail -24
```

本机短跑末尾出现 Concurrent Mark Abort。只有 Start 不能证明已产出可用的老年代候选区。对齐相邻 Full GC 或退出记录再解释终止原因。未观察到 Mixed 时先延长同一进程的负载时间，分别启动十次短进程无法延续上一个堆的标记进度。

[实验源码](../../../../labs/jvm/Probe.java) · [环境与验收条件](../../../../labs/jvm/README.md)

[返回 HotSpot 源码路线](map.md)
