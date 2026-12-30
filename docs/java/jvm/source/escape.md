# 逃逸分析：50 万个 Pair 为什么分配了零字节

两个方法都创建 Pair 并返回 y 减 x，一个还把对象写入静态 volatile 字段。字节码中都有 new。本机预热后每轮前者分配 0 字节，后者分配 12000000 字节。这个差距从哪里来？

![架构图 · Allocate 节点、局部引用、字段与对象边、逃逸状态、标量替换候选、反优化恢复信息](../../../figures/jvm-escape.svg)

## 沿连接图追踪对象身份

[HotSpot 21 · opto/escape.cpp 第 1985 行](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/hotspot/share/opto/escape.cpp#L1985) · `ConnectionGraph::find_scalar_replaceable_allocs`

C2 将分配对象、引用和字段关系放进连接图，传播逃逸状态。local 中的 Pair 若已内联且身份不可观察，可以将两个字段化为编译器值，进一步化简差值。escape 把引用发布到全局位置，其他线程可能读取，需要保留可观察对象。不逃逸只是候选条件，控制流合并、无法内联的调用和对象形态都可能阻止消除。

消除分配不代表把整个对象搬到线程栈。字段可能存在于寄存器、溢出槽或直接成为常量。若优化帧需要回到解释器，Deoptimization::realloc_objects 等路径能按保存的信息重新物化对象并恢复字段。还需区分运行时真实分配、编译器逻辑对象和 JFR 采样事件。

## 为何候选列表需要反复扫描

```text
假设对象 A 持有 B 的引用
检查每个候选对象的字段与使用者
若发现新的不可替换约束 → 更新候选状态，再扫一轮
状态不再变化 → 结束
```

find_scalar_replaceable_allocs 的外层循环以 found_nsr_alloc 控制收敛。某次检查改变一个节点后，已经走过的使用关系也可能需要重新判断。即便对象最终保留在候选集，还需要后续优化成功才会移除实际分配。

## 用开关构造反事实

在仓库根目录运行 [实验脚本](../../../../labs/jvm/run.sh) `sh labs/jvm/run.sh`，进入首行打印的目录后执行以下命令。

```sh
grep '^local=' jit+.log jit-.log
```

每段循环 500000 次，ThreadMXBean 只统计当前线程。关闭 DoEscapeAnalysis 后本机第三轮两段均为 12000000 字节，约每个 24 字节。这是当前对象布局下的观测。先核对 sum 和最终发布对象，再看编译层级。volatile 写也增加成本，因此不能把两段耗时差全部归给分配。若结果仍是零，检查循环化简和分配消除等其他优化。

[实验源码](../../../../labs/jvm/Probe.java) · [环境与验收条件](../../../../labs/jvm/README.md)

[返回 HotSpot 源码路线](map.md)
