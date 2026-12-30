# 分层编译：从调用计数到 OSR 和反优化

同一个方法在日志里出现四次，是否编译器反复失败？先看编译编号、层级、百分号和入口字节码位置。普通入口与循环中途入口是不同的编译任务。

![流程图 · 解释执行、调用或回边事件、评估队列压力、C1 收集画像、C2 优化编译、假设失效后重建帧](../../../figures/jvm-jit.svg)

## 两个入口共用一套方法画像

[HotSpot 21 · compiler/compilationPolicy.cpp 第 1021 行](https://github.com/openjdk/jdk/blob/jdk-21%2B35/src/hotspot/share/compiler/compilationPolicy.cpp#L1021) · `CompilationPolicy::common`

解释执行为层级 0。C1 的 1、2、3 层分别对应无画像、有限画像与完整画像，4 层通常由 C2 承担。CompilationPolicy 的 common 和 call_event 会结合当前层级、调用与回边计数、画像成熟度及队列反馈决定下一步。简单方法可以停在较低层。一次调用内的长循环也能通过回边使 OSR 编译变热。

OSR 允许正在执行的循环在指定字节码位置切入编译代码。若基于单态接收者的内联假设后来不成立，守卫可能触发 uncommon trap。运行时依靠调试信息恢复解释器的局部变量、操作数栈和内联帧。made not entrant 只说明旧代码不再接收新入口，更高层版本替换也能产生这行，不能单独证明发生了异常反优化。

## 沿 common 的早返回分支阅读

```text
i = invocation_count     b = backedge_count
强制简单编译 → simple
平凡方法 → 根据编译模式选择简单层或完全优化
其他方法 → 根据当前层级和反馈继续判断
```

把只返回一个字段的 getter 和十万次循环放在一起观察。前者即便调用频繁也可能停在简单层，后者一次进入即可积累大量回边。只调整调用次数无法控制这两个输入。

## 读一次真实编译记录

在仓库根目录运行 [实验脚本](../../../../labs/jvm/run.sh) `sh labs/jvm/run.sh`，进入首行打印的目录后执行以下命令。

```sh
grep 'Probe::' jit+.log | head -16
javap -c -p Probe | grep -A38 'void jit'
```

本机 Probe::local 先出现层级 3，再出现 4，随后旧版本 made not entrant。Probe::jit 还有带 % 和 @ 34 的记录，34 是字节码偏移，需以自己的 javap 为准。脚本使用 -Xbatch 降低后台编译时序干扰，它会改变延迟，不能拿这次运行当生产性能基线。

[实验源码](../../../../labs/jvm/Probe.java) · [环境与验收条件](../../../../labs/jvm/README.md)

[返回 HotSpot 源码路线](map.md)
