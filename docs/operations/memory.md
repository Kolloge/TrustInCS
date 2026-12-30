# 堆占用上涨时如何证明对象被错误保留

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
