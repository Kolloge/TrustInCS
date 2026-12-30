# 运行时内存：堆、栈、元空间与 RSS 的四本账

把 -Xmx 设为 512 MiB，容器给 640 MiB，能否保证不被终止？先算 200 个线程各保留 1 MiB 地址空间。这个乘积是虚拟地址预算，不能直接加到当前 RSS，也不能当作线程未来的物理内存上限。

![架构图 · 进程地址空间、Java Heap、类元数据、线程栈、Code Cache、本地缓冲区](../../../figures/jvm-memory.svg)

## 从规范区域找到实际持有者

[HotSpot 21 · services/memTracker.cpp 第 55 行](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/hotspot/share/services/memTracker.cpp#L55) · `MemTracker::initialize`

JVMS 的方法区描述共享的类结构、运行时常量池和方法信息。HotSpot 把多数 Klass 元数据放在元空间，Java 可见的 Class 镜像及其静态引用槽在堆上，编译后的 nmethod 占用 Code Cache。类卸载依赖定义加载器的可回收性。一个长寿命线程的 contextClassLoader 就可能同时保住堆内对象和类元数据。

MemTracker 初始化时决定跟踪级别。NMT 按子系统记录虚拟内存保留和提交，以及被跟踪的 malloc。reserved 给出地址范围，committed 表示已提交，RSS 还受缺页、共享页和操作系统回收影响。第三方库自行分配的内存也可能落在 NMT 之外。排查时同时采样进程 RSS、容器 memory.current、堆已用量和 NMT 差值。

## 如何从增长曲线缩小范围

```text
Heap used 回落 + RSS 平稳 → 检查已提交页是否仍被 JVM 保留
Class committed 上升 + 加载器增多 → 按加载器分组
Thread reserved 上升 → 对照平台线程数与 Xss
direct 容量持平 + RSS 上升 → 继续排查映射文件与本地库
```

跟踪级别在初始化时解析为 off、summary 或 detail。临时执行 jcmd 无法补录进程启动以来没有采集的数据。计划重启取证时先用 summary 测量开销，确有定位本地调用点的需要再评估 detail。

## 把一个堆内包装器与 8 MiB 堆外容量分开

在仓库根目录运行 [实验脚本](../../../../labs/jvm/run.sh) `sh labs/jvm/run.sh`，进入首行打印的目录后执行以下命令。

```sh
grep -E 'direct delta|Java Heap|Class |Thread |Other |Code ' native.log
```

Probe.native 分支先取 direct 缓冲池总容量，再把缓冲区挂到静态 sink。本机差值 8388608 字节。NMT 的 Other 可能包含额外分配，不能与这个数字一一对应。长进程用 jcmd PID VM.native_memory baseline，压测后取 VM.native_memory summary.diff。若 Class 持续增长，联查 VM.classloader_stats，先定位加载器再查引用链。

[实验源码](../../../../labs/jvm/Probe.java) · [环境与验收条件](../../../../labs/jvm/README.md)

[返回 HotSpot 源码路线](map.md)
