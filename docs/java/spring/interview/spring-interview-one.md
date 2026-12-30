# Spring 相关面经

## BeanFactory、FactoryBean 和 ObjectFactory

BeanFactory 按名称或类型查找对象。FactoryBean 封装产品创建过程。假设名为 client 的工厂实现了 FactoryBean，getBean("client") 返回产品，getBean("&client") 返回工厂本身。ObjectFactory 的 getObject 则是按需取得依赖的窄接口。

## 容器能替业务对象保证线程安全吗？

常规并发查找中，容器协调单例创建和发布。两个请求拿到同一个 Bean 后，方法调用不会自动串行化。若 Bean 用实例字段保存当前用户，线程 A 写入后线程 B 可以覆盖它。

用两个线程在写入后等待同一屏障，再读取字段。至少一个请求会读错。改用方法参数传递用户，再跑同样的交错。另见 [并发计数实验](../../util/map/java-util-map-concurrenthashmap-code.md)。



---

[返回 TrustInCS 目录](../../../../README.md)
