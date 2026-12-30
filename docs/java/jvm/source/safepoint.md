# 安全点：把一次停顿拆成到达、操作与退出

监控报告接口卡住 80 ms，GC 日志最大暂停只有 2 ms。需要知道请求当时在运行、等锁、等网络，还是正好遇到另一种 VM 操作。只用最大暂停值无法解释某个请求。

![时序图 · VM 线程、应用线程、VM 操作、发布同步请求、各线程进入安全状态、执行完成后恢复](../../../figures/jvm-safepoint.svg)

## 从同步请求读到线程状态

[HotSpot 21 · runtime/safepoint.cpp 第 352 行](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/hotspot/share/runtime/safepoint.cpp#L352) · `SafepointSynchronize::begin`

SafepointSynchronize::begin 建立全局同步状态，安排线程检查并等待满足安全条件。编译代码在特定位置轮询。处于可安全检查的阻塞或本地状态的线程可以被视作安全，返回 Java 前要经过状态转换检查。长时间得不到 CPU 的运行线程可能拉长到达阶段。不能简单把所有 native 调用归类为阻塞安全点。

本机 G1CollectForAllocation 一行记录 Reaching 12709 ns、Cleanup 375 ns、At safepoint 1881000 ns、Leaving 2083 ns，合计 1896167 ns。Time since last 描述间隔，不能加进去。对应的 GC pause 通常落在同一时间窗内，不能再相加。到达阶段不同线程停止的时刻也不完全相同。

## 一次到达慢与操作慢的对照

```text
记录 A    Reaching 42 ms    At safepoint 2 ms
记录 B    Reaching 1 ms     At safepoint 43 ms
```

两条假设记录忽略清理和退出，合计相同。A 优先采集调度延迟、容器 cpu.stat 和线程运行状态。B 优先按 VM 操作名称查找 GC 分项或其他全局操作。对 A 直接增大堆，并不能缩短线程等候调度的时间。

## 按统一时钟做区间交集

在仓库根目录运行 [实验脚本](../../../../labs/jvm/run.sh) `sh labs/jvm/run.sh`，进入首行打印的目录后执行以下命令。

```sh
grep 'Safepoint "' g1-384.log | tail -4
```

若请求区间为 100 到 180 ms，安全点区间为 110 到 112 ms，最多直接重叠 2 ms。另查队列积压带来的间接放大。若日志使用 uptime，而应用用墙钟，下一次同时打开 time 和 uptimemillis 并记录进程启动时刻。到达慢查 CPU 限流，操作慢再按 VM 操作名拆分。

[实验源码](../../../../labs/jvm/Probe.java) · [环境与验收条件](../../../../labs/jvm/README.md)

[返回 HotSpot 源码路线](map.md)
