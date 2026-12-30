# 对象创建：从 new 到 TLAB 退役与慢路径

一个 64 KiB 数组放不进当前线程的分配缓冲区，是否立刻触发 Young GC？在本机第一条 TLAB 汇总中，slow allocs 达到 324，refills 只有 4。一次慢分配不等于一次 GC。

![流程图 · 解析并初始化类、计算对齐大小、尝试推进 top、不足时评估余量、补充或绕过 TLAB、清零并安装对象头](../../../figures/jvm-allocation.svg)

## 沿 top、end 和剩余空间做决定

[HotSpot 21 · gc/shared/memAllocator.cpp 第 268 行](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/hotspot/share/gc/shared/memAllocator.cpp#L268) · `MemAllocator::mem_allocate_inside_tlab_slow`

TLAB 是堆中划给线程的一段连续空间。快路径检查对齐后的请求是否放得下，推进 top 就能保留空间。若剩 48 KiB，请求 64 KiB，假定 refill_waste_limit 为 8 KiB，直接退役损失过大。慢路径记录这次绕行，保留 TLAB 给小对象，本次尝试在外部分配。若只剩 4 KiB 则可退役并申请新缓冲区。实际阈值随分配行为调整，采样也可能人为缩短可用区。

读 ObjAllocator::initialize 与 finish。普通对象需满足字段默认值，安装 mark 和 Klass，使 GC 能正确解析对象。数组还要设置长度。字节码 invokespecial 调用构造器发生在分配之后，构造失败不会自动撤销已保存的 this 引用。C2 若消除分配，整条运行时路径都可能不执行。

## 对象头安装为什么也涉及内存序

```text
普通对象    mem_clear → finish
数组        准备元素默认值与长度 → finish
finish      安装初始 mark → release_set_klass → 返回 oop
```

并发收集器看到非空 Klass 后，需要按正确布局解释内存。release 存储使之前的清零、mark 和长度等先行可见。它保护 VM 内部解析顺序，发生在 Java 构造器业务赋值之前，不能为业务线程间的对象发布提供替代保证。

## 让同一负载绕过 TLAB

在仓库根目录运行 [实验脚本](../../../../labs/jvm/run.sh) `sh labs/jvm/run.sh`，进入首行打印的目录后执行以下命令。

```sh
grep -m 3 'TLAB totals' g1-8.log
java -Xmx96m -XX:+UseG1GC -XX:-UseTLAB -Xlog:gc+tlab=debug Probe heap 8 64
```

关闭后核对 payloadKiB 与 retainedKiB 仍一致。汇总消失不意味着停止分配。改变块大小时要同步调整槽数，才能固定保留字节数。对象大小估算用 alignUp(数组头 + 元素数 × 元素宽度，对齐单位)，不要把数组长度直接当作对象总大小。

[实验源码](../../../../labs/jvm/Probe.java) · [环境与验收条件](../../../../labs/jvm/README.md)

[返回 HotSpot 源码路线](map.md)
