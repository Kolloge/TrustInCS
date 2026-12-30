# 结构化并发中的截止时间和失败传播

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
