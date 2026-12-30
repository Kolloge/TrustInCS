# 简单工厂与工厂方法的区别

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
