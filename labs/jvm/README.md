# HotSpot 21 对照实验

使用完整的 64 位 HotSpot JDK 21（Linux x64 或 macOS ARM64）和 POSIX shell。确保 java、javac、javap、jfr 来自同一个 JDK。macOS 可以先执行以下命令。

```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
export PATH="$JAVA_HOME/bin:$PATH"
```

从仓库根目录运行 `sh labs/jvm/run.sh`。脚本在新建的临时目录编译，不修改系统参数。首行输出日志目录，保留文件供复盘。进入该目录后使用默认类路径当前目录，若预设了 CLASSPATH 请先执行 `export CLASSPATH=.`。各分支均在独立 JVM 运行。建议保留至少 1 GiB 可用内存。ZGC 需要支持分代模式的平台，受限地址空间下可能无法启动。

| 命令或文件 | 验收条件 | 不能从中推出 |
| --- | --- | --- |
| java Probe publish | 读到 41，超时则失败 | 单次调度证明所有内存序 |
| java Probe load | 初始化一次、类型隔离、首次失败与后续错误不同 | 两线程一定竞争了锁 |
| java Probe roots | 清除弱引用后 get 返回 null | 对象已被回收 |
| java Probe native | direct 总容量至少增加 8 MiB | RSS 增量恰好相同 |
| jit+.log 与 jit-.log | 对照开启或关闭逃逸分析，校验和均为一百万 | 固定分配量或通用性能排名 |
| serial、g1、zgc 的 8 与 384 槽日志 | 最后一轮数据完整，日志存在 GC 事件 | 不同暂停阶段可直接等价比较 |
| large.log | 1 MiB Region 下观测到非零 Humongous 区域 | 每次都发生 Full GC |
| heap.jfr 与 events.txt | jfr 能解析录制并列出垃圾收集事件 | 采样覆盖每一次分配 |

`java -Xmx96m Probe heap 384 64` 的两个参数为保留槽数与单个数组 KiB，保留载荷限制为 32 MiB。脚本只对确定性行为与证据文件做检查，不把具体编译层级、暂停毫秒或采样数设为通过门槛。

[回到阅读路线](../../docs/java/jvm/source/map.md)
