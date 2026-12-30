# Java 内存模型：从 volatile 发布到 C2 内存屏障

读线程看见 ready 为真，为什么一定读到 41？关键在于谁写了哪一个变量，以及读到了哪个发布动作。把 payload 放在堆上并不能单独给出这个保证。

![时序图 · 写线程、发布标志、读线程、先写 payload 再发布、观察 ready 为真、读取 payload 返回 41](../../../figures/jvm-jmm.svg)

## 画出四个动作的偏序

[HotSpot 21 · opto/memnode.cpp 第 3267 行](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/hotspot/share/opto/memnode.cpp#L3267) · `MemBarNode::make`

写 payload → 写 volatile ready，来自线程内程序顺序。对同一 volatile 变量的写与同步顺序中后续的读建立 synchronizes-with。读到 true 后才读 payload，又得到一条程序顺序边。传递性连接首次写和末次读。本例只有一次发布且没有后续覆盖。若循环复用布尔标志，消费者可能把上一轮的 true 与下一轮正在改写的数据配对，需要版本或队列协议。

读 MemBarNode::make 的 opcode 分支，区分 Acquire、Release 与 Volatile 节点。它们约束 C2 图上的内存操作移动，最终由目标平台匹配规则选择指令。x86 与 AArch64 的指令序列可以不同。GC 写屏障维护对象图，JMM 屏障约束可见性与有序性，同一条引用写可能需要两者。volatile 计数器的读取、加一、回写仍可交错。

## 把读写约束标到编译图上

```text
写线程    普通写 payload → Release → volatile 写 ready
读线程    volatile 读 ready → Acquire → 普通读 payload
额外约束  volatile 写与后续 volatile 读的顺序也要保持
```

这是约束示意。MemBarNode 的工厂按操作码创建不同节点，OnSpinWait 走独立分支。仅看到工厂定义不能证明机器码保留了每个屏障。要验证实际指令，必须对照相同架构、编译层级和最终反汇编。

## 检查同步边有没有被测试框架代替

在仓库根目录运行 [实验脚本](../../../../labs/jvm/run.sh) `sh labs/jvm/run.sh`，进入首行打印的目录后执行以下命令。

```sh
java Probe publish && javap -p -c Probe
```

读任务先启动，写入发生在 start 之后，Future.get 只把结果交回主线程。Thread.onSpinWait 是提示，不能建立发布边。若把 ready 改成普通字段，即使一次也未失败仍不能证明安全。也别在循环里加 println，它引入了额外同步。对照 [JLS 17.4.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html#jls-17.4.5) 逐边检查。

[实验源码](../../../../labs/jvm/Probe.java) · [环境与验收条件](../../../../labs/jvm/README.md)

[返回 HotSpot 源码路线](map.md)
