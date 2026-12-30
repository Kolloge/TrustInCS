# volatile 与 happens-before：发布配置为什么有效？

写线程先把普通字段 payload 设为 42，再将 volatile 字段 ready 置为 true。读线程读到 true 后，还能读到初始值 0 吗？在下面这个只有一个发布者、只发布一次且不再改写 payload 的程序中，答案是不能。

![volatile 与 happens-before：发布配置为什么有效？](../../../figures/juc-jmm.svg)

## 把保证画成三条有方向的边

```text
写线程   W(payload=42)  →  Wv(ready=true)
                              ↓
读线程                     Rv(ready=true)  →  R(payload)
```

同一线程内的两条横线来自程序顺序。中间的竖线来自对同一 volatile 变量的写与同步顺序中后续读之间的 synchronizes-with 关系。根据 [JLS 17.4.5](https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html#jls-17.4.5) 的传递性，写 payload 发生在读取 payload 之前。这个论证不需要猜测 CPU 何时把缓存行写回内存。

交换写线程的两条语句，就失去了从后写 payload 指向读方的那条路径。即使跑一百万次结果仍为 42，也不能由此恢复缺失的保证。Thread.onSpinWait 只是处理器提示，不会补上一条同步边。

## 从字节码到访问模式

```sh
javac -d /tmp labs/juc/Publication.java
javap -p -v -c -classpath /tmp Publication
```

查看 ready 字段的 ACC_VOLATILE 标志。访问指令依旧是 getstatic 和 putstatic，字节码没有一个叫 volatile 的独立指令。JIT 根据字段属性、目标架构和周围指令生成满足规范的机器代码。不能把某一段 x86 汇编当作所有平台都使用的屏障序列。

打开 VarHandle 的访问模式说明。getAcquire 与 setRelease 可用于设计单向发布协议，读方要观察到对应的发布。getOpaque 不能直接充当这个例子的跨字段发布屏障。需要全量 volatile 语义时选择 getVolatile 和 setVolatile。不要只改一端的访问模式。

## 实验：两个线程为何最后只加了一次？

在仓库根目录使用 JDK 21 运行 [Publication.java](../../../../labs/juc/Publication.java)。

```sh
java labs/juc/Publication.java
```

第一段先提交读者，再由提交线程完成发布。若先写 payload 再提交任务，Executor 自身的任务提交保证也能发布先前动作，反而难以隔离 ready 的作用。Future.get 发生在读者产生结果之后，用于把结果带回测试线程。

第二段把 `counter++` 展开。两个任务各读到 0，屏障确认双方都完成读取，随后都写回 1。字段一直是 volatile，结果却稳定为 1。屏障强制了一种合法的交错。它说明复合操作可以丢失更新，不能估计真实生产中发生的频率。

## 一次发布扩展到多次更新

若写方在 ready 长期为 true 时原地修改两个字段，读方无法辨别它们来自哪次更新。把配置做成不可变对象，一次替换引用，再用一个局部变量完成整次请求的读取。

```java
record Limits(int max, int timeoutMs) {}
volatile Limits current = new Limits(8, 200);
// 同一次请求只读取一次 current
Limits snapshot = current;
```

若配置内部有 Map，要先冻结内容或防御性复制。多个写者都基于旧配置做增量更新时，单次引用替换仍可能覆盖他人的修改，继续看 [CAS](cas.md)。

## 对照源码

OpenJDK 21 GA · [AtomicInteger](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/util/concurrent/atomic/AtomicInteger.java) · [VarHandle](https://github.com/openjdk/jdk/blob/jdk-21-ga/src/java.base/share/classes/java/lang/invoke/VarHandle.java)

---

[并发专题](map.md) · [知识库首页](../../../../README.md)
