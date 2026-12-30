# ZGC 并发重定位：暂停很短为何仍有分配等待

暂停总计只有零点几毫秒，吞吐却掉了一半。先分清全局暂停、单个分配线程等待，以及应用和 GC 同时争抢 CPU 的时间。三者都能拉高请求延迟，Pause 汇总只覆盖第一项。

![流程图 · 暂停开始标记、并发追踪、暂停检查闭包、选择迁移集合、暂停切换阶段、并发重定位](../../../figures/jvm-relocate.svg)

## 按源码拆解一次年轻代收集

[HotSpot 21 · gc/z/zGeneration.cpp 第 520 行](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/hotspot/share/gc/z/zGeneration.cpp#L520) · `ZGenerationYoung::collect`

ZGenerationYoung::collect 在 pause_mark_start 后执行 concurrent_mark。注意 pause_mark_end 外层的循环。如果短暂停内无法结束工作，就回到 concurrent_mark_continue，之后再尝试收尾。所以不能假设每轮日志固定只有三次暂停。接着释放标记资源，重置并选择重定位集合，暂停切换重定位状态，之后并发搬迁。

并发回收需要时间换空间。若可分配余量为 32 MiB，业务以 400 MiB/s 消耗，忽略中途归还时只有约 80 ms。若下一批可用页在 120 ms 后才到，线程可能遇到 Allocation Stall。真实系统还受页大小、代际晋升、突发流量和并发回收速度影响。先估算时间窗口再核对日志。

## 分清三种统计单位

```text
周期       按 GC 编号聚合，保留 Y 与 O 阶段标签
全局暂停   按 Pause 开始与结束时间计算重叠
线程等待   按线程和 Allocation Stall 区间归属请求
```

假设两位工作线程在同一段 5 ms 内都等待分配，线程累计等待可达 10 ms，墙钟只过了 5 ms。两类数字不能直接相加。跨代与并发阶段也可能重叠。

## 分别查阶段与等待

在仓库根目录运行 [实验脚本](../../../../labs/jvm/run.sh) `sh labs/jvm/run.sh`，进入首行打印的目录后执行以下命令。

```sh
grep -E 'Pause |Concurrent Relocate|Allocation Stall' zgc-384.log | head -18
```

Allocation Stalls 汇总中全是 0 也会匹配，需核对计数和单线程记录。先固定堆扩大 CPU 配额，再单独扩大堆，观察吞吐、等待和进程 CPU 是否同向变化。没有等待但延迟恶化时，检查调度、锁竞争和下游队列，不能据此认定 GC 线程已饱和。

[实验源码](../../../../labs/jvm/Probe.java) · [环境与验收条件](../../../../labs/jvm/README.md)

[返回 HotSpot 源码路线](map.md)
