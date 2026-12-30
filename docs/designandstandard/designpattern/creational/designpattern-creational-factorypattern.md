# 简单工厂与工厂方法的区别

## 工厂的返回值应当共享多久？

用渠道代码作键的表可以登记三种值。查表动作相同，资源生命周期却完全不同。

| 表中保存 | 创建时机 | 主要风险 |
| --- | --- | --- |
| 无状态转换函数 | 装配时 | 闭包意外捕获请求数据 |
| 共享客户端 | 启动时或懒初始化 | 非线程安全的可变状态、连接未关闭 |
| 创建函数 | 每次请求 | 高峰期间重复建连 |

shipping.py 注册的是转换函数。把未知渠道改成默认回退到 kg，原来“未知渠道不触发库存查询”的断言就会失败。默认回退还可能把克数当公斤计费。若客户端初始化代价很高，把创建移到独立装配阶段，在应用停止时由同一个所有者释放。对并发懒加载另测失败后的重试次数。

在仓库根目录运行 [实验源码](../../../../labs/shipping.py)。环境依赖见 [实验指南](../../../../labs/README.md)。

```sh
python3 labs/shipping.py
```

继续阅读 [Spring 基础知识点](../../../java/spring/basics/spring-base-one.md)。

发货服务只依赖 Carrier。应用启动时把已配置的客户端装入注册表，业务侧按渠道查找。

```java
Carrier select(String code) {
    Carrier carrier = carriers.get(code);
    if (carrier == null) throw new IllegalArgumentException(code);
    return carrier;
}
```

这是注册表式选择，共享实例要能承受并发调用。若每次请求都需要独立状态，可以登记 Supplier，选择后调用 get 创建对象。

## 何时用工厂方法

当基类的发货流程固定，而不同子类要覆盖 createCarrier 决定具体产品时，才体现了工厂方法的继承结构。测试时增加未知渠道用例，确认失败发生在发送前，避免默认路由误发。

---

[返回 TrustInCS 目录](../../../../README.md)
