# IoC 启动：refresh 何时把定义变成单例？

给容器注册一个创建 Channel 的 Supplier，先不调用 refresh。此时能看到名为 shipping 的 BeanDefinition，却没有 Channel 实例。要确定实例在哪一步出现，先把工厂的定义表和单例注册表分开观察。

![IoC 启动：refresh 何时把定义变成单例？](../../../figures/spring-refresh.svg)

## 从 AnnotationConfigApplicationContext 往下走

无参构造器准备读取器和扫描器。注解基础设施会登记一批内部处理器。registerBean 将用户提供的类型、名称和创建函数放进定义。这里保存的是构造对象的规则，Supplier 还没有执行。

在 AbstractApplicationContext.refresh 中按下表设置断点。表格选择与本例相关的阶段，省略国际化消息源和事件广播器等分支。

| 调用点 | 观察对象 | 对 shipping 的预期 |
| --- | --- | --- |
| obtainFreshBeanFactory | 实际的 BeanFactory 实现 | 定义已经存在 |
| invokeBeanFactoryPostProcessors | 注册表处理器和普通工厂处理器 | 本例的工厂回调能看到定义，看不到单例 |
| registerBeanPostProcessors | 实例处理器列表 | 后续创建的 Bean 可被注入和包装 |
| finishBeanFactoryInitialization | preInstantiateSingletons | 普通非懒加载单例触发创建 |
| finishRefresh | ContextRefreshedEvent | 可查询成品对象 |

### 两类后处理器的工作时刻

BeanDefinitionRegistryPostProcessor 可以继续向注册表增加定义。PostProcessorRegistrationDelegate 需要处理这一阶段新发现的注册表处理器，然后调用工厂后处理逻辑。ConfigurationClassPostProcessor 就在这里解析配置类并注册额外定义。

BeanPostProcessor 面向具体对象。若在工厂处理器里调用 getBean 拉起大量业务实例，部分实例可能早于其他处理器的注册，后来的自动代理或注入就未必能作用于它们。调整定义时只拿 BeanDefinition，依赖运行时实例的工作应移到合适的生命周期回调。

## 追踪一次 doGetBean

先将别名和工厂引用前缀规范化，再查共享实例。没有命中时，按父容器、合并定义、显式 dependsOn 和作用域等路径处理。普通单例通过注册表的创建回调进入 createBean。这里要区分两种 getSingleton 重载：一个负责查已有对象，另一个接受 ObjectFactory，在必要时执行创建。把所有断点都下在构造器上，会错过缓存命中和作用域选择。

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/ContainerTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=ContainerTest#definitionsBeforeInstances test
```

实验把 definition 和 create 分别写入列表，断言 refresh 之前没有记录，之后按该顺序出现。再按名称与类型查找，验证返回同一引用。这个结论针对该定义。基础设施对象、被其他 Bean 提前依赖的对象以及用户主动查询的对象都可能更早被创建。

### 只换一个变量复测

给 shipping 的注册增加 `bd -> bd.setLazyInit(true)`，并把刷新后的断言改为只有 definition。第一次按类型取对象后才应增加 create。再添加一个非懒加载、构造器直接需要 Channel 的 Bean。若刷新时重新出现 create，就找到了依赖链提前触发实例化的证据。

## 对照源码

[AbstractApplicationContext](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-context/src/main/java/org/springframework/context/support/AbstractApplicationContext.java) · [PostProcessorRegistrationDelegate](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-context/src/main/java/org/springframework/context/support/PostProcessorRegistrationDelegate.java) · [DefaultListableBeanFactory](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/DefaultListableBeanFactory.java) · [AbstractBeanFactory](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/AbstractBeanFactory.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
