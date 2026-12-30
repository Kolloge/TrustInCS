# CompletableFuture：完成栈、异常传播与超时副作用

一个请求等待库存服务 20 ms 后超时，客户端开始重试。稍后第一笔请求仍完成写入。原任务继续运行与 Future 已经异常完成可以同时成立。先区分任务执行、结果容器和依赖阶段三者的生命周期。

## 一个源阶段如何唤醒下游？

JDK 21 的 result 为 null 时表示结果未就绪。正常的 null 返回值需要内部哨兵，异常由 AltResult 等内部表示承载。普通完成路径通过 CAS 决定哪一次正常完成或异常完成生效。显式强制覆盖结果的 obtrude 系列是另外的管理接口，不应用来协调正常业务竞争。

沿 thenApply → uniApplyStage 跟踪。若源已有结果，可直接处理；否则把包含源、下游和函数的 UniApply 节点接入依赖栈。注册与完成可能交错，登记后还要尝试触发，避免错过刚刚发生的完成。postComplete 从栈中取出依赖并调用 tryFire，后续阶段又能推动自己的依赖。不能依赖同一源上多个回调的注册顺序。

| 操作 | 输入与输出关系 | 典型误用 |
| --- | --- | --- |
| thenApply | T 转为 U | 回调返回 Future 导致嵌套 |
| thenCompose | T 转为另一个阶段并展平 | 在回调里主动 join 阻塞工作线程 |
| thenCombine | 两个正常结果合并 | 以为能自动取消失败分支的同伴 |
| handle | 处理结果或异常并生成新值 | 把所有错误转换成正常空对象 |
| whenComplete | 观察完成结果 | 回调自身抛异常可能改变下游结果 |

非 Async 回调可能由完成源阶段的线程执行，也可能在注册时由调用线程直接执行。阻塞 I/O 应显式指定执行器并设计容量边界。Async 只说明调度方式，不会自动产生独立的下游资源。

![CompletableFuture：完成栈、异常传播与超时副作用](../../../figures/juc-future.svg)

## 从 allOf 到 orTimeout 的三个断言

在仓库根目录使用 JDK 21 运行 [Stages.java](../../../../labs/juc/Stages.java)。

```sh
java labs/juc/Stages.java
```

第一段以 4 为源值，thenCompose 得到 8，再与 3 相加得到 11。第二次 complete(99) 无法改写结果。第二段让一项先失败，另一项保持未完成；这时 allOf 仍未完成。补齐最后一项后才得到异常完成。需要失败即取消时必须另外设计取消协议。

第三段先确认执行线程已经进入任务，再安装 orTimeout。它返回原 Future，对同一对象的观察者都有影响。定时动作先赢得结果，get 抛 ExecutionException，原因是 TimeoutException。随后释放门闩，执行线程仍将 written 写入独立观察对象。原 Future 保持异常完成。

### 什么情况下应该只限制一个观察者？

多个请求共享同一份正在加载的缓存时，某个读者只想等 20 ms。可以给源阶段创建独立的依赖视图，例如 `source.copy().orTimeout(20, MILLISECONDS)`。这样超时只完成该副本，底层任务是否继续由共享加载策略决定。另一个选择是有时限的 get，它只限制这次阻塞等待。

CompletableFuture.cancel(true) 不提供可靠的执行线程中断控制。需要真实取消时，把剩余预算传给 HTTP 或数据库客户端，保留可取消的底层句柄。即使取消成功，写操作仍需业务幂等和结果核对。

## 对照源码

OpenJDK 21 GA · [CompletableFuture](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/CompletableFuture.java) · [CompletionStage](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/CompletionStage.java) · [FutureTask](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/FutureTask.java)

---

[并发专题](map.md) · [知识库首页](../../../../README.md)
