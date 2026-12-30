# G1 调度：IHOP、Mixed 与大对象分配

一次申请 512 KiB 的 byte 数组，在 1 MiB Region 上会发生什么？载荷加上数组头和对齐已经超过半区。G1 把它当作 Humongous 对象，即便业务只增加了几个字节，也可能改变整条分配路径。

![流程图 · 估算老年代增长、比较启动阈值、并发标记、筛选老区、按预算组成 Mixed、疏散并更新预测](../../../figures/jvm-policy.svg)

## 预测何时启动和每次搬多少

[HotSpot 21 · gc/g1/g1Policy.cpp 第 697 行](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/hotspot/share/gc/g1/g1Policy.cpp#L697) · `G1Policy::need_to_start_conc_mark`

need_to_start_conc_mark 把非年轻代占用和本次申请纳入判断，并检查当前收集阶段。自适应 IHOP 利用标记耗时与老年代增长速率预留时间。举例说，增长 80 MiB/s、完成标记需 2 s，仅增长就要留 160 MiB，还要容纳年轻代和疏散余量。这个乘积用于容量估算，不能替代源码的实际阈值公式。

Mixed 在年轻代之外加入选定老区。收益要看能回收多少空间，也要看扫描和复制成本。MaxGCPauseMillis 是预测目标。压低它可能减少单次工作量却增加频率。大对象走 humongous_obj_allocate，需要连续 Region，尾区未用部分也可能浪费。即使总空闲足够，连续区间不足仍会产生压力。

## 手算一次并发启动判断

```text
若即将进入 Mixed，返回否
请求字节 = 非年轻区容量 + 申请字数 × HeapWordSize
超过 IHOP 阈值 且 处于 young-only 且 未到 Mixed 前的年轻代回收 → 请求启动
```

这里用的是 non_young_capacity_bytes，并非堆中所有活对象的精确字节数。假设阈值为 60 MiB，非年轻区容量 56 MiB，申请 4 MiB 时恰好相等，源码采用严格大于，此分支尚未触发。多申请一个字才会继续判断收集阶段。

## 只跨过半区边界

在仓库根目录运行 [实验脚本](../../../../labs/jvm/run.sh) `sh labs/jvm/run.sh`，进入首行打印的目录后执行以下命令。

```sh
grep -m 4 'Humongous regions' large.log
java -Xmx96m -XX:+UseG1GC -XX:G1HeapRegionSize=1m -Xlog:gc+heap=info:file=small.log Probe heap 16 511
grep -m 4 'Humongous regions' small.log
```

固定 16 槽，分别测试 512 与 511 KiB。看 Humongous regions 的非零计数和回收前后变化。两组累计载荷因整除略有不同，不能直接比较耗时。若生产负载有明显尺寸峰值，先验证分块与流式处理，再评估改变 Region 大小带来的回收粒度变化。

[实验源码](../../../../labs/jvm/Probe.java) · [环境与验收条件](../../../../labs/jvm/README.md)

[返回 HotSpot 源码路线](map.md)
