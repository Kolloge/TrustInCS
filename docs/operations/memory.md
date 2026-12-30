# 堆占用上涨时如何证明对象被错误保留

## 用固定工作线程构造一条可验证的引用链

Retention.java 在同一个工作线程上依次执行两个任务。第一次不清理，后一个任务读到了前一个任务的标记；第二次在 finally 清理，再读得到 null。把标记换成包含数组的对象，可用相同路径验证被保留的内存。

### 从现象到根因

1. 先确认执行器是否复用线程，记录工作线程标识和任务边界。若每次新建线程，实验的前提已经改变。
2. 在测试环境暂停执行器关闭之前，观察工作线程到 ThreadLocalMap.Entry.value 的引用路径。不要把敏感堆转储上传到公开仓库。
3. 对照任务总数和活跃线程数。每个线程只有一个固定键时，被保留的最后一个对象数量通常受工作线程数限制。若每次都产生不同键或值内部持续追加，增长模型会不同。

这组实验同时暴露了上下文污染和对象保留。前者即使只保留一个很小的字符串也可能造成错误订单归属，不能只看内存曲线决定是否修复。

在仓库根目录运行 [实验源码](../../labs/Retention.java)。环境依赖见 [实验指南](../../labs/README.md)。

```sh
java labs/Retention.java
```

继续阅读 [ThreadLocal 原理分析](../java/concurrent/thread/java-thread-threadlocal.md)。

先运行 [GC 实验](../java/jvm/java-jvm-tuning.md)。两组实验都分配 512 MiB 的数组载荷，环形数组只保留 2 或 12 MiB。后者的占用基线更高，但保留数量有界。泄漏判断还需要业务生命周期证据。

## 采集对照

在有权限的测试进程上执行下列命令，替换 PID。先确认磁盘空间和采集成本，录制文件可能含敏感运行信息。

```sh
jcmd PID GC.heap_info
jcmd PID JFR.start name=orders settings=profile duration=60s filename=orders.jfr
jfr summary orders.jfr
```

等待录制结束后再运行最后一行。比较预热后、稳定负载中、停止流量并排空队列后三个窗口。分配采样反映对象从哪里产生，无法单独证明对象仍然存活。

## 找到责任边界

若订单已结束但对象仍由线程池的 ThreadLocalMap 持有，先复现 [线程复用](../java/concurrent/thread/java-thread-threadlocal.md)。若由重试队列持有，检查下游故障和积压年龄。必要时在隔离环境采集堆转储，沿 GC Roots 查强引用。修复后按相同请求量重放，验证占用回落和业务结果。

---

[返回 TrustInCS 目录](../../README.md)
