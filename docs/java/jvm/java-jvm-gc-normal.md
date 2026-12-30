# JDK 21 的垃圾收集器怎么选

以 HotSpot 21 为例，先写出业务约束，再做对照实验。

| 工作负载 | 候选参数 | 需要验证 |
| --- | --- | --- |
| 小堆、CPU 很少的工具 | `-XX:+UseSerialGC` | 启动耗时与峰值内存 |
| 离线批处理 | `-XX:+UseParallelGC` | 总完成时间和 CPU 成本 |
| 在线接口 | `-XX:+UseG1GC` | 暂停分布和请求尾延迟 |
| 暂停预算很紧 | `-XX:+UseZGC` | 并发回收需要的 CPU 和堆余量 |

固定 JDK、容器配额、堆上限和请求分布，预热后重复测试。若 ZGC 缩短了暂停但吞吐下降，检查并发回收与业务线程是否在争抢 CPU。G1 的暂停目标也无法保证每次请求都在目标内返回。

[延伸阅读](https://docs.oracle.com/en/java/javase/21/gctuning/available-collectors.html)

---

[返回 TrustInCS 目录](../../../README.md)
