# 配置类增强：两个 @Bean 方法为何返回不同对象？

配置类声明了 channel 和 holder 两个 Bean。holder 方法体里直接调用 channel()。两次创建的 Channel 字段都是 "a"，用 equals 会误以为它们相同。测试特意使用 record，并分别检查 assertSame 与 assertNotSame。

![配置类增强：两个 @Bean 方法为何返回不同对象？](../../../figures/spring-config.svg)

## 解析阶段和创建阶段分开看

ConfigurationClassPostProcessor 先从注册表挑出配置候选，再由 ConfigurationClassParser 处理导入、扫描和 Bean 方法。ConfigurationClassBeanDefinitionReader 把方法描述变成定义。实例工厂方法通常会留下 factoryBeanName 和 factoryMethodName。这里登记了“以后找哪个对象调用哪个方法”，没有把每个方法立即执行一遍。

随后在 enhanceConfigurationClasses 中处理需要完整增强的配置类。普通的 `@Configuration` 默认开启 proxyBeanMethods。增强类覆盖可拦截的 Bean 方法，使方法间调用可以回到容器。关闭这个选项不会让 Bean 定义消失。

## 如何避免调用自身形成无限递归？

阅读 ConfigurationClassEnhancer.BeanMethodInterceptor.intercept。若当前方法就是容器为了创建该产品而调用的工厂方法，需要调用原始方法体生成对象。若是另一个 Bean 方法在配置实例上调用它，增强逻辑可以解析 Bean 名称并回到 BeanFactory 取对象。

```java
@Bean Channel channel() { return new Channel("a"); }
@Bean Holder holder() { return new Holder(channel()); }
```

Full 模式中，第二行取得容器管理的 Channel。Lite 模式下，第二行只是一条 Java 调用，会再执行一次 new。容器里仍然只有一个名为 channel 的单例定义；额外对象没有通过这次 Bean 创建流程，也不自动获得该定义对应的初始化、销毁和代理行为。

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/ContainerTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=ContainerTest#configurationModes test
```

测试分别启动两个独立上下文，断言持有者中的引用与各自容器的 Channel 是否相同。跨上下文比较没有意义，因为单例作用域本来就依附于所属容器和定义。

## 一种不依赖方法拦截的写法

```java
@Bean Holder holder(Channel channel) {
    return new Holder(channel);
}
```

容器负责解析方法参数，两种配置模式都可得到正确依赖。把 Lite 改成这个版本，再把第二个断言改为 assertSame。这里的配置类增强与事务 AOP 都可能用到子类技术，但作用点不同。不要从 Bean 方法能自调用推出普通业务方法的 this 调用也会进入事务代理。

## 对照源码

[ConfigurationClassPostProcessor](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-context/src/main/java/org/springframework/context/annotation/ConfigurationClassPostProcessor.java) · [ConfigurationClassParser](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-context/src/main/java/org/springframework/context/annotation/ConfigurationClassParser.java) · [ConfigurationClassEnhancer](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-context/src/main/java/org/springframework/context/annotation/ConfigurationClassEnhancer.java) · [ConfigurationClassBeanDefinitionReader](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-context/src/main/java/org/springframework/context/annotation/ConfigurationClassBeanDefinitionReader.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
