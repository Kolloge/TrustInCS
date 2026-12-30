# FactoryBean：一个名字怎样指向工厂和产品？

名为 shipping 的对象实现 FactoryBean&lt;Channel&gt;。getBean("shipping") 返回 Channel，getBean("&shipping") 返回工厂。在调试器里展开 singletonObjects，却只看到了 Factory。产品到底放在哪里？

![FactoryBean：一个名字怎样指向工厂和产品？](../../../figures/spring-factory.svg)

## 沿一次名称查找分两段

AbstractBeanFactory.doGetBean 先得到规范名称。工厂解引用前缀影响最终返回的对象，并不会凭空创建另一个名为 &shipping 的单例定义。取到注册对象后，getObjectForBeanInstance 才判断调用者是要工厂本身，还是工厂生产的对象。

| 查询 | 返回 | 这次是否需要 getObject |
| --- | --- | --- |
| getBean("&shipping") | Factory 实例 | 否 |
| 第一次 getBean("shipping") | Channel("v1") | 是 |
| 第二次同名查询 | 同一个 Channel 引用 | 本例不需要 |
| getBeanFactory().getSingleton("shipping") | 注册的 Factory | 否 |

FactoryBeanRegistrySupport 在 getObjectFromFactoryBean 里处理产品缓存。工厂报告产品为单例且工厂本身已作为共享对象注册时，产品可缓存在 factoryBeanObjectCache。工厂对象的 scope 和产品的 isSingleton 是两项设置，不能只看其中一项。

## 提前判断产品类型有什么代价？

按类型查找时，容器可能需要在实际创建产品之前判断它能否匹配 Channel。测试中的 getObjectType 直接返回 Channel.class。若实现依赖远程连接或必须先创建产品才能给出类型，类型探测就可能产生额外工作，甚至让类型查找漏掉预期候选。不要让类型查询触发不可逆操作。

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/ContainerTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=ContainerTest#factoryAndProduct test
```

实验使用普通 FactoryBean，未要求急切初始化产品。先断言刷新后工厂的 calls 为 0，再查询两次产品并断言只创建一次。把工厂的 isSingleton 改成 false，应该观察到工厂仍是同一实例，产品分别变为 v1 和 v2。SmartFactoryBean 的急切初始化设置会改变首次创建时机。

## 产品由谁销毁？

工厂负责定义产品的创建语义。不要假定产品必然经历与普通 Bean 完全相同的属性注入与销毁回调链。若产品持有长期连接，明确约定由工厂管理、关闭，或交给独立的受管 Bean。可以给工厂和产品各增加关闭计数，在上下文退出后核对调用次数。

## 对照源码

[AbstractBeanFactory](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/AbstractBeanFactory.java) · [FactoryBeanRegistrySupport](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/FactoryBeanRegistrySupport.java) · [DefaultSingletonBeanRegistry](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/DefaultSingletonBeanRegistry.java) · [FactoryBean](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/FactoryBean.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
