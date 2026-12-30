# 分代 ZGC：染色指针、读屏障与写屏障

对象在并发搬迁时，应用线程可能从字段中读出旧地址。若直接解引用，就会访问错误位置。分代 ZGC 把堆中引用表示与应用使用的地址分开，通过屏障把引用恢复到当前可用状态。

![时序图 · 应用线程、屏障缓冲区、GC 线程、记录槽地址与旧值、处理跨代边与标记、重定位后按需修复](../../../figures/jvm-zgc.svg)

## 以一次 ring[index] = block 为例

[HotSpot 21 · gc/z/zBarrier.cpp 第 266 行](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/hotspot/share/gc/z/zBarrier.cpp#L266) · `ZBarrier::heap_store_slow_path`

JDK 21 需要同时指定 UseZGC 和 ZGenerational。堆内染色指针携带阶段相关元数据。读屏障检查颜色，快路径恢复可用地址。慢路径可能经过 relocate_or_remap，借助转发表找到新位置或协助搬迁。修复槽位时必须防止覆盖线程刚写入的新值，因此不能把旧地址转换后无条件写回。

分代设计把更多标记工作移到写屏障。heap_store_slow_path 接收字段地址 p 和先前值 prev，有可用缓冲区时先批量记录，不能缓冲时直接处理。旧值用于维护标记快照，老年代字段地址帮助年轻代追踪外部入边。记住地址后仍要读取当前内容，因为同一槽位可能被覆盖多次。详见 [JEP 439](https://openjdk.org/jeps/439)。

## 跟踪写屏障的三个参数

```text
p       被覆盖的引用槽位置
prev    此前保存的染色引用
addr    供慢路径处理的地址
可缓冲 → add(p, prev)    否则 → mark_and_remember(p, addr)
```

注意 heap_store_slow_path 的返回值为 addr。它处理屏障义务，字段的新值写入还需回到调用处追踪。若只在这个方法统计次数，会漏掉内联快路径，也无法从次数推断跨代引用数量。

## 对比两种模式的日志词汇

在仓库根目录运行 [实验脚本](../../../../labs/jvm/run.sh) `sh labs/jvm/run.sh`，进入首行打印的目录后执行以下命令。

```sh
head -20 zgc-384.log
java -XX:+UseZGC -Xms96m -Xmx96m -Xlog:gc*:file=single.log Probe heap 384 64
```

在 JDK 21 上第二条命令选择非分代模式。比较 Y、O 阶段与单代周期。日志说明启用了哪条收集路径，不能证明某次写一定触发缓冲区慢路径。若要比较屏障成本，还要控制引用写频率、CPU 配额和预热，单看停顿会遗漏并发工作。

[实验源码](../../../../labs/jvm/Probe.java) · [环境与验收条件](../../../../labs/jvm/README.md)

[返回 HotSpot 源码路线](map.md)
