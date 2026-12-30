# 结构化并发中的截止时间和失败传播

## 用真实子任务验证失败传播与关闭顺序

在仓库根目录用 JDK 21 运行 [Scope.java](../../labs/Scope.java)。这是 JDK 21 的预览 API，使用其他版本时应先核对结构化并发的接口变化。

```sh
java --enable-preview --source 21 labs/Scope.java
```

库存任务先发出 ready 信号，再进入可中断的等待。价格任务等到信号后抛出业务异常。ShutdownOnFailure 发起关闭，库存任务收到中断并记录标志。父线程在 join 后调用 throwIfFailed，核对异常根因。离开 try 块后再断言库存任务确实收到了中断。

把最后一个断言移到 join 刚返回时会产生竞态。作用域启动关闭后，join 可以先返回，子任务未必已经跑完清理逻辑。若把库存等待换成无法响应中断的 I/O，还需给网络客户端配置独立的截止时间。实验不会向真实库存系统发请求。

继续阅读 [虚拟线程能保护数据库吗？](virtual.md)。

一个订单详情页并发读取价格和库存。任一失败就无法展示可购买状态，推荐商品则允许缺失。把三项都放进同一个失败即取消的作用域，会让推荐超时拖垮购买流程。

## 画出任务树

```text
请求 300 ms
├─ 必需结果，截止于第 250 ms
│  ├─ 价格
│  └─ 库存
└─ 推荐，截止于第 100 ms，超时返回空列表
```

用单调时钟保存请求开始时间。假设鉴权已用 70 ms，库存调用最多只剩 180 ms。串行对两个 Future 各等待 250 ms 会重复花掉同一份预算。

## 对照 JDK 21 预览 API

[JEP 453](https://openjdk.org/jeps/453) 中可用 StructuredTaskScope.ShutdownOnFailure 表达必需分支。以下片段需 JDK 21 的预览开关，price 和 stock 由调用方提供。不同版本预览 API 可能不兼容。

```java
try (var scope = new StructuredTaskScope.ShutdownOnFailure()) {
    var p = scope.fork(this::price);
    var s = scope.fork(this::stock);
    scope.joinUntil(deadline);
    scope.throwIfFailed();
    return new Detail(p.get(), s.get());
}
```

让价格在第 30 ms 失败，库存阻塞 2 秒。分别测试响应中断和忽略中断的客户端。作用域关闭会等待子任务结束，超时返回并无硬保证。还要配置下游超时。取消无法撤销已经提交的写入，参见 [事件回放](../distributed/replay.md)。

---

[返回 TrustInCS 目录](../../README.md)
