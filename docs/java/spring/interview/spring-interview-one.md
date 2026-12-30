# Spring 相关面经

[Spring 源码专题](../source/map.md) · [七种事务传播与 H2 行集对照](../source/propagation.md)

## 同一个对象，为什么查找安全却仍可能串单？

假设 singleton 保存可变字段 currentOrder。线程 A 调用 getBean，写入 42；线程 B 拿到同一个引用，写入 43；A 继续处理时读到 43。即使每次查找都拿到了完全初始化的对象，请求隔离仍然失败。

### 按职责定位源码

[DefaultSingletonBeanRegistry](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/DefaultSingletonBeanRegistry.java) 管理容器中的单例注册和获取。对比它与业务方法的调用栈，查找完成后，业务代码不会继续持有容器的创建锁。把字段改为 volatile 只能改变可见性，无法建立订单与请求的绑定。

用 Lifecycle 的 a、b 验证单例身份，再在两个调用栈中分别使用局部变量。若共享的是可变集合，局部变量只是复制引用，测试还需要在一侧修改内容并检查另一侧。若想在入口保存调用上下文，先读线程池复用的反例。

在仓库根目录运行 [实验源码](../../../../labs/framework/run.sh)。环境依赖见 [实验指南](../../../../labs/README.md)。

```sh
sh labs/framework/run.sh
```

继续阅读 [ThreadLocal 原理分析](../../concurrent/thread/java-thread-threadlocal.md)。

## 为什么同一个 write 方法只在外部调用时开启事务？

[Transactions.java](../../../../labs/framework/Transactions.java) 使用真正的 Spring 事务注解和代理，用一个记录调用的 PlatformTransactionManager 代替 JDBC 管理器。与前面的 Lifecycle 共用运行脚本。分别对比三条调用链。

```text
bean.write(false)  → begin → write → commit
bean.submit()      →         write
bean.write(true)   → begin → write → rollback
```

[TransactionInterceptor.invoke](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-tx/src/main/java/org/springframework/transaction/interceptor/TransactionInterceptor.java) 将代理调用交给 TransactionAspectSupport.invokeWithinTransaction。外部调用进入拦截器，按事务属性选择管理器，正常返回走提交，业务异常按规则决定回滚。本实验抛出的是未检查异常 IllegalStateException。

submit 自身没有事务注解，它在目标对象内部调用 this.write，调用没有重新经过代理。若把注解改到 submit 上，外层可以开启事务，但内部 write 的独立传播设置仍不会在这种调用方式下生效。需要独立的事务边界时，可将写入职责提取到另一个受代理的 Bean。

实验验证拦截器如何调用管理器，不执行数据库提交。真实回滚还要检查数据源、事务管理器绑定和异常是否在方法内被吞掉。可结合 [InnoDB 双会话实验](../../../database/MySQL/MySQL-base-one.md) 验证数据可见性。

## BeanFactory、FactoryBean 和 ObjectFactory

BeanFactory 按名称或类型查找对象。FactoryBean 封装产品创建过程。假设名为 client 的工厂实现了 FactoryBean，getBean("client") 返回产品，getBean("&client") 返回工厂本身。ObjectFactory 的 getObject 则是按需取得依赖的窄接口。

## 容器能替业务对象保证线程安全吗？

常规并发查找中，容器协调单例创建和发布。两个请求拿到同一个 Bean 后，方法调用不会自动串行化。若 Bean 用实例字段保存当前用户，线程 A 写入后线程 B 可以覆盖它。

用两个线程在写入后等待同一屏障，再读取字段。至少一个请求会读错。改用方法参数传递用户，再跑同样的交错。另见 [并发计数实验](../../util/map/java-util-map-concurrenthashmap-code.md)。



---

[返回 TrustInCS 目录](../../../../README.md)
