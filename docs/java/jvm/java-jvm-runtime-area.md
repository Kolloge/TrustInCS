# 一次方法调用里的栈、堆与方法区

深入阅读 · [运行时内存：堆、栈、元空间与 RSS 的四本账](source/memory.md)

## 从强引用路径解释一笔请求为什么没有释放

![从强引用路径解释一笔请求为什么没有释放](../../figures/thread-local.svg)

在 [Retention.java](../../../labs/Retention.java) 中，线程池只有一名工作线程。第一次任务返回后，局部栈帧已经退出，第二次任务仍能读到 A。沿着 Thread → threadLocals → table → Entry.value 看，值的所有者仍然存活。

### 如何区分三种生命周期

| 动作 | 立即改变什么 | 仍不能保证什么 |
| --- | --- | --- |
| 方法返回 | 本次调用结束 | 外部引用消失 |
| remove | 删除当前线程的绑定 | 对象立刻被回收 |
| 工作线程终止 | 线程退出时清理线程局部状态 | 其他集合也释放了同一对象 |

把任务改成返回一个持有大数组的对象，再把 Future 长期放在列表中。即使用 finally 清理 ThreadLocal，Future 仍可能保存结果。比较两条引用路径时，先检查谁真正控制对象生命周期，再决定清理哪个容器。

在仓库根目录运行 [实验源码](../../../labs/Retention.java)。环境依赖见 [实验指南](../../../labs/README.md)。

```sh
java labs/Retention.java
```

继续阅读 [ThreadLocal 原理分析](../concurrent/thread/java-thread-threadlocal.md)。

假设请求线程执行 `Order o = new Order(id)`，再调用 `cache.put(id, o)`。从 JVM 规范的抽象模型看，当前栈帧的局部变量表可以保存引用，实例来自共享堆。类的字段描述和方法信息属于方法区。HotSpot 的元空间承担类元数据存储，不能把所有静态字段的值都算进元空间。

## 方法返回后，谁还持有订单？

栈帧退出，缓存仍可能通过静态字段可达。此时看堆转储里的引用路径，先找缓存、队列和线程持有的对象。若递归没有终止条件，优先看 StackOverflowError 的重复调用帧，扩大堆无法解决递归深度问题。

排查时区分规范与实现。JIT 可以消除未逃逸的分配，源码中的 new 次数不能直接当成实际分配量。

[延伸阅读](https://docs.oracle.com/javase/specs/jvms/se21/html/jvms-2.html#jvms-2.5)

---

[返回 TrustInCS 目录](../../../README.md)
