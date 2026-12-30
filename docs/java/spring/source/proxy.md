# AOP 代理选择：JDK、CGLIB、final 与自调用

给订单服务同时定义 submit 与 write。submit 的实现只有一句 this.write()。从容器外调用 submit，日志记录了一次通知。换成 CGLIB 后，为什么仍然没有第二次？

![AOP 代理选择：JDK、CGLIB、final 与自调用](../../../figures/spring-proxy.svg)

## 代理选择与方法拦截是两个判断

测试使用 ProxyFactory(target) 推断 Service 接口。在 DefaultAopProxyFactory.createAopProxy 中观察 optimize、proxyTargetClass 和是否存在用户提供的代理接口。普通接口场景可以选择 JDK 动态代理。要求按类代理时，具体、可继承的目标类可以使用 CGLIB。目标本身就是接口、JDK 代理类等情况还有额外分支。

这里显式控制 ProxyFactory，未使用 Boot 的默认 AOP 配置。排查项目时先调用 AopUtils.isJdkDynamicProxy 和 isCglibProxy 查看现有事实，再查自动代理创建器的配置。不要根据是否实现接口直接猜测线上代理类型。

## 沿两条入口读同一次调用

| 路径 | 源码入口 | 关键观察值 |
| --- | --- | --- |
| JDK 代理 | JdkDynamicAopProxy.invoke | 代理接口上的 Method，目标对象实际类型 |
| CGLIB | DynamicAdvisedInterceptor.intercept | 可覆盖的方法、目标来源、通知链 |
| 目标内部 | Orders.submit → this.write | 接收者是执行方法的目标实例 |

两种代理都可能在入口获得目标实例并将调用转给它。执行到 this.write 时，接收者是目标自身，调用没有再次从外部代理进入。测试先断言方法表只有 submit，随后直接调用 proxy.write，方法表才出现 write。

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/ProxyTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=ProxyTest#proxyBoundaries+finalMethod test
```

第二个测试使用没有接口的 LocalOrders。normal 与 final 的 fixed 都返回常量，前者可以被子类覆盖，后者不能。两个调用都返回了正确字符串，但通知只记录 normal。这个观察限于类代理。若某方法是接口方法且实现方法为 final，JDK 入口仍可在委派前拦截接口调用。

## 代理可见范围影响 API 设计

没有经过代理的实例、内部直接调用与不可覆盖的方法是三类不同问题。把 write 移到独立受管服务，让 submit 调用注入的服务引用，通常比依赖当前代理的线程上下文更清楚。若使用 AspectJ 字节码编织，应另按编织连接点分析。与 [配置类方法增强](config.md) 对照，可以看到同样使用子类技术也能产生不同的调用边界。

## 对照源码

[ProxyFactory](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-aop/src/main/java/org/springframework/aop/framework/ProxyFactory.java) · [DefaultAopProxyFactory](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-aop/src/main/java/org/springframework/aop/framework/DefaultAopProxyFactory.java) · [JdkDynamicAopProxy](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-aop/src/main/java/org/springframework/aop/framework/JdkDynamicAopProxy.java) · [CglibAopProxy](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-aop/src/main/java/org/springframework/aop/framework/CglibAopProxy.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
