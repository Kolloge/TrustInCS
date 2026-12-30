# 用 GC 日志验证延迟假设

## 在本地复现

仓库根目录使用 JDK 21 运行下方命令。先编译，避免把编译器的分配算进实验。

```sh
javac -d /tmp labs/Heap.java
java -Xms32m -Xmx32m "-Xlog:gc*:file=/tmp/trust-gc.log:uptime,level,tags" -cp /tmp Heap 8
grep 'Pause' /tmp/trust-gc.log | head
```

环形数组保留 8 个 256 KiB 的块。把最后一个参数改为 48，先保存首轮日志再运行。两轮分配总量相同，保留的数据从 2 MiB 增到 12 MiB。比较多轮回收后的占用低点，注意晋升时机也会影响结果。

## 线上如何判断

把慢请求窗口与暂停时间对齐。若请求耗时 800 ms，窗口内只有一次 6 ms 暂停，继续检查线程排队、连接池等待和下游耗时。若同负载下多次完整回收后的低点持续抬升，再对比对象直方图和引用路径。单次峰值不足以证明泄漏。

---

[返回 TrustInCS 目录](../../../README.md)
