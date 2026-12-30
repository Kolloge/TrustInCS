# Bean 生命周期：从构造、注入到销毁回调

Managed 同时有字段注入、PostConstruct、InitializingBean、自定义 start，还有三种销毁方法。若把数据库预热放进构造器，能否取得注入的 Channel？如果预热需要事务，放到 PostConstruct 是否已经能从 this 调到事务代理？

![Bean 生命周期：从构造、注入到销毁回调](../../../figures/spring-lifecycle.svg)

## 把 doCreateBean 分成四个观察点

1. **创建原始实例**。createBeanInstance 选择构造器、工厂方法或供应函数。示例通过 Supplier 创建 Managed，构造器拿到了 trace，但此时 channel 仍为空。构造器参数与字段注入的时间不同。
2. **处理属性**。populateBean 给 InstantiationAwareBeanPostProcessor 介入机会。注入处理器按字段元数据解析依赖。若某个处理器提前拒绝属性填充，后续行为会不同。
3. **初始化**。initializeBean 调用相应 Aware 回调，经过初始化前处理器，调用初始化方法，再经过初始化后处理器。后处理器返回的引用可发生变化，所以最终暴露对象和原始对象应分开记录。
4. **注册销毁逻辑**。容器根据作用域、接口和销毁元数据决定是否登记清理。注册发生在创建期间，真正执行在关闭或显式销毁时。

## 实验中的完整轨迹

```text
construct → injected → afterPropertiesSet → start → after
close()
preDestroy → destroy → shutdown
```

injected 在注解回调中记录，表示此时已经能看到字段。CommonAnnotationBeanPostProcessor 通过父类的生命周期元数据执行 PostConstruct。InitializingBean.afterPropertiesSet 和自定义 start 在 invokeInitMethods 中执行。测试中的 after 来自单独注册的处理器，只说明它执行过，不能推出它一定是整个容器最后一个处理器。

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/ContainerTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=ContainerTest#initAndDestroy test
```

把 setup 改为抛出业务异常，观察 refresh 的根因以及后续回调是否出现。失败对象尚未走完创建流程，不能把已经打开的外部资源完全寄托在未来的销毁回调上。构造和初始化失败路径应在取得资源的一层安排清理。

## 生命周期与代理的交点

在常规代理模式中，PostConstruct 通常发生在目标对象最终包装之前。即使因循环依赖提前生成了代理，目标对象内的 this 也没有自动变成代理。需要提交数据库的启动任务可以委托给另一个已受事务代理管理的服务。若任务还依赖完整应用就绪时序，对照 [Boot Runner](launch.md)。对于 prototype，容器不会像普通单例那样负责完整的销毁阶段。

## 对照源码

[AbstractAutowireCapableBeanFactory](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/AbstractAutowireCapableBeanFactory.java) · [InitDestroyAnnotationBeanPostProcessor](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/annotation/InitDestroyAnnotationBeanPostProcessor.java) · [DisposableBeanAdapter](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/DisposableBeanAdapter.java) · [CommonAnnotationBeanPostProcessor](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-context/src/main/java/org/springframework/context/annotation/CommonAnnotationBeanPostProcessor.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
