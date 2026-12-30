# 调优实战：固定分配总量，复盘 G1、ZGC 与 JFR

假设批处理服务把在途批次数从 8 调到 384，单个批次仍是 64 KiB。请求开始排队。先提出可被推翻的判断。如果问题来自保留窗口，缩短窗口后，在相同总载荷下，回收后占用和复制压力应当一起下降。

![流程图 · 固定输入与堆、改变存活窗口、核对 GC 编号、分离暂停与等待、复查分配栈、按服务指标验收](../../../figures/jvm-tuning.svg)

## 把输入、在途数据与回收结果列在一起

[HotSpot 21 · gc/g1/g1CollectedHeap.cpp 第 403 行](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/hotspot/share/gc/g1/g1CollectedHeap.cpp#L403) · `G1CollectedHeap::attempt_allocation_slow`

Probe.heap 每次生成 8192 个数组，累计载荷 512 MiB，堆固定 96 MiB。环形数组覆盖旧引用，结束时校验每个槽的首字节。G1 分配慢路径可能重试、获取新分配区或请求收集。第一条暂停 23M→22M 只说明本次净下降约 1 MiB。要区分幸存和未参与回收的区域，还需读 region 与 phases 记录。

本机 Corretto 21.0.9、macOS ARM64 单次记录如下。每列为暂停次数、合计毫秒、最长毫秒。ZGC 统计阶段暂停，G1 和 Serial 统计暂停结束记录，次数不能跨算法直接排名。保留窗口改变还会影响执行速度与实际每秒分配量。短进程包含预热，数据只用于复核分析方法。

## 为什么申请失败后还要在锁内重试

```text
线程 A    当前分配区不足，等待 Heap_lock
线程 B    切换分配区，释放 Heap_lock
线程 A    获锁后再试 attempt_allocation_locked，可能成功
```

慢路径首次观察的空间状态可能早已失效。源码在锁内重试，避免发起多余收集。统计失败重试次数、实际 GC 次数和用户可见等待时，要分别计量。仅凭一条慢分配样本无法得出扩堆结论。

## 用 JFR 交叉检查分配来源

| 收集器 | 8 槽 · 次 / 总 ms / 最大 ms | 384 槽 · 次 / 总 ms / 最大 ms |
| --- | --- | --- |
| Serial | 20 / 2.687 / 0.417 | 29 / 34.497 / 3.900 |
| G1 | 10 / 2.699 / 0.471 | 37 / 30.463 / 2.154 |
| 分代 ZGC | 31 / 0.073 / 0.007 | 42 / 0.072 / 0.006 |

从表中可以再算一步。G1 平均每次约从 0.27 ms 升到 0.82 ms，频率变化还需除以运行时长。次数增加与单次变贵同时存在。下一步用 [疏散分项](g1.md) 检查复制耗时，结合 [安全点日志](safepoint.md) 排除到达慢，再检查 [分配等待](relocate.md)。

在仓库根目录运行 [实验脚本](../../../../labs/jvm/run.sh) `sh labs/jvm/run.sh`，进入首行打印的目录后执行以下命令。

```sh
jfr summary heap.jfr
jfr print --events jdk.GarbageCollection,jdk.ObjectAllocationSample heap.jfr | head -80
```

heap.jfr 来自独立的 G1 运行，不能拿 GC 编号与前一次进程配对。分配采样按 weight 估算热点，不能逐条数对象。若短跑没有样本，延长同一进程的负载。线上回放固定请求到达率、CPU、堆和预热时长，交替运行两组至少五轮，报告吞吐、P99、错误率、暂停占比及 RSS。若等待转移到业务队列或吞吐跌破目标，回退窗口并限制上游并发。

[实验源码](../../../../labs/jvm/Probe.java) · [环境与验收条件](../../../../labs/jvm/README.md)

[返回 HotSpot 源码路线](map.md)
