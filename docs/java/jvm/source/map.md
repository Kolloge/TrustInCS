# HotSpot 源码路线：一次分配如何变成暂停

同一段下单代码，每次只构造一个订单，为什么分配计数可以为零？为什么堆使用量下降时，进程 RSS 依然很高？先确定观察的是字节码、机器码、堆内存还是进程，再去找负责维护该状态的代码。

![架构图 · Java 请求线程、解释器与编译帧、对象与引用、堆和元空间、并发 GC 线程、安全点与日志](../../../figures/jvm-map.svg)

## 从一条引用跨过三层边界

[HotSpot 21 · runtime/javaThread.cpp 第 1401 行](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/hotspot/share/runtime/javaThread.cpp#L1401) · `oops_do_frames`

设订单保存在静态数组中。数组元素是引用，订单实例在堆上，类型信息经对象头关联到 Klass。执行方法时，同一引用还可能出现在寄存器或栈槽。GC 若移动订单，需要更新可见的引用位置。沿 JavaThread 的帧遍历读到 frame 的根处理，再看编译器生成的 OopMap。仅凭源码里局部变量的作用域，无法确定某个安全点上还剩哪些根。

源码对照固定到 OpenJDK 21 GA（jdk-21+35）。下文每个链接指向对应 C++ 文件和入口行。解释器模板、C1、C2 都可能生成内联快路径，运行时辅助函数只覆盖部分执行。Corretto 21.0.9 的日志用于展示读法，补丁版本、CPU 与容器配额都可能改变结果。

## 先复现一次，再选择阅读分支

```sh
sh labs/jvm/run.sh
```

脚本打印日志目录。进入该目录再运行后续命令。先看 bytecode.txt 中两个 new，再比较 jit+.log 的分配字节，最后看 g1-384.log 的停顿。三种证据分别回答编译输入、实际分配与回收成本。不要把三个独立 JVM 的时间戳拼成一次请求。

[实验源码](../../../../labs/jvm/Probe.java) · [环境与验收条件](../../../../labs/jvm/README.md)

## 按问题选择阅读路径

### 进程占用与线程可见性

- [运行时内存：堆、栈、元空间与 RSS 的四本账](memory.md)
- [Java 内存模型：从 volatile 发布到 C2 内存屏障](jmm.md)

### 加载、初始化与分配

- [类加载：同名字节码为什么无法赋值](loader.md)
- [类初始化：并发等待、递归与失败记忆](init.md)
- [对象创建：从 new 到 TLAB 退役与慢路径](allocation.md)

### 从可达性到区域回收

- [GC Roots：引用链、弱引用与最后一次使用](roots.md)
- [标记、复制与整理：用一张对象图推导回收成本](algorithms.md)
- [G1 疏散：Region、记忆集与跨区引用](g1.md)
- [G1 并发标记：SATB 怎样保护被删除的边](mark.md)
- [G1 调度：IHOP、Mixed 与大对象分配](policy.md)

### 低暂停与并发回收

- [分代 ZGC：染色指针、读屏障与写屏障](zgc.md)
- [ZGC 并发重定位：暂停很短为何仍有分配等待](relocate.md)

### 热代码与对象消除

- [分层编译：从调用计数到 OSR 和反优化](jit.md)
- [逃逸分析：50 万个 Pair 为什么分配了零字节](escape.md)

### 停顿与性能复盘

- [安全点：把一次停顿拆成到达、操作与退出](safepoint.md)
- [调优实战：固定分配总量，复盘 G1、ZGC 与 JFR](tuning.md)
