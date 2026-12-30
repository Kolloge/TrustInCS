# 类初始化：并发等待、递归与失败记忆

一个请求报 ExceptionInInitializerError，后续所有请求都报 NoClassDefFoundError。文件明明在 classpath 上，为什么第二次像是找不到类？两次错误对应同一个 Class 的不同状态。

![时序图 · 线程 A、初始化锁、线程 B、登记初始化线程、发现已有执行者、结束后唤醒等待者](../../../figures/jvm-init.svg)

## 跟踪状态和锁的所有权

[HotSpot 21 · oops/instanceKlass.cpp 第 1036 行](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/hotspot/share/oops/instanceKlass.cpp#L1036) · `InstanceKlass::initialize_impl`

initialize_impl 先确保链接，进入初始化锁检查状态。其他线程正在初始化就等待并重新检查。同一线程递归请求会直接返回，因此静态字段相互依赖时可能读到默认值。当前线程登记为初始化者后释放锁，再初始化所需的父类和声明默认方法的相关接口，随后运行类初始化方法。两线程互相等待对方类完成仍可能死锁。

成功路径发布 fully_initialized 并通知等待者。失败时设置 initialization_error。初始化表达式抛出的 NumberFormatException 属于非 Error，首次触发者通常得到包装异常，再次主动使用该类会收到 NoClassDefFoundError。应保留第一次失败的 cause。重复请求不会重跑同一个 Class 的初始化器。

## 同线程递归时的反例

```java
static class Order {
    static int a = readB();
    static int b = 41;
    static int readB() { return b; }
}
```

Probe 的 load 实验会校验两个字段。准备后两个字段都是 0。初始化 a 调用 readB 时，当前线程正是初始化者，不会重新执行初始化。此时 b 仍为 0，最后得到 a 等于 0、b 等于 41。把 b 改为编译期常量再比较字节码。

## 区分常量内联、加载与主动使用

在仓库根目录运行 [实验脚本](../../../../labs/jvm/run.sh) `sh labs/jvm/run.sh`，进入首行打印的目录后执行以下命令。

```sh
javap -c -p 'Probe$Ticket' && java Probe load
```

Class.forName 的 initialize 参数为 false。ID 是编译期常量，引用它不会触发初始化。VALUE 来自 ++starts，两个调用者最终都读到 1。该断言验证只执行一次，并不保证本轮发生了等待。Broken 分支连续两次读取同一非常量字段，分别检查异常链和失败状态。

[实验源码](../../../../labs/jvm/Probe.java) · [环境与验收条件](../../../../labs/jvm/README.md)

[返回 HotSpot 源码路线](map.md)
