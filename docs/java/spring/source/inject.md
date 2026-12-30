# 依赖注入：从 DependencyDescriptor 到候选消歧

容器中同时有 air 和 sea 两个 Channel。Router 的三个参数分别要求默认渠道、指定的海运渠道和全部渠道。三个参数的业务类型相近，但它们描述的是三种不同的依赖请求。

![依赖注入：从 DependencyDescriptor 到候选消歧](../../../figures/spring-inject.svg)

## 一个注入点怎样到达 BeanFactory？

构造器注入要先得到参数，才能生成实例。沿 ConstructorResolver 的参数解析进入 BeanFactory.resolveDependency。字段注入发生在实例化之后，经 AutowiredAnnotationBeanPostProcessor.postProcessProperties 和缓存的注入元数据处理。两条路径最终都需要描述目标类型、注解、泛型和注入点信息。

实验使用单一构造器的 record。为排除同名快捷匹配，默认参数名使用 preferred，注册名用 air 和 sea。显式限定的参数名为 fallback，使用 Qualifier 指定 sea。

## 给 doResolveDependency 的不同分支做标记

| 依赖形式 | 重点观察 | 本例结果 |
| --- | --- | --- |
| Channel preferred | 单值选择，Primary 参与消歧 | air |
| 带限定符的 Channel fallback | 候选资格筛选 | sea |
| Map&lt;String, Channel&gt; | 多值依赖，保留匹配的名称与实例 | air 和 sea |
| ObjectProvider | 保存按需解析能力 | 调用查找方法时再判断 |

Spring 6.2 的 doResolveDependency 存在按名称、建议名称等快捷路径，也会提前处理可解析值和多元素依赖。只有进入一般候选解析分支，才需要沿 findAutowireCandidates 和 determineAutowireCandidate 继续追踪。不要背成每次都先加载全部 Bean 再按一个固定优先级排序。

### Primary 与 Qualifier 为什么可以得出不同结果？

Qualifier 限制哪些候选符合当前注入点。Primary 影响多个合格候选中的单值选择。被限定符排除的 air 不会因为标为 Primary 就重新进入集合。另一方面，Map 需要多个值，不能因为存在首选项就把其他合法渠道丢掉。

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/ContainerTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=ContainerTest#resolveCandidates test
```

第二个上下文注册 a 和 b，不设置首选项。getIfUnique 返回 null，getIfAvailable 抛 NoUniqueBeanDefinitionException。后者允许缺失，却没有要求忽略歧义。若某个 Bean 自己初始化失败，两种 API 也不能保证把创建错误吞成 null。

## 排障时保留哪几份信息？

先记录实际注入点的 ResolvableType、参数名称与限定符，再查候选定义的来源、是否允许自动注入、是否为首选。最后检查代理对外暴露的类型。JDK 接口代理可能无法按具体实现类注入，此时加 Primary 并不能解决类型不匹配。

## 对照源码

[AutowiredAnnotationBeanPostProcessor](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/annotation/AutowiredAnnotationBeanPostProcessor.java) · [ConstructorResolver](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/ConstructorResolver.java) · [DefaultListableBeanFactory](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/DefaultListableBeanFactory.java) · [QualifierAnnotationAutowireCandidateResolver](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/annotation/QualifierAnnotationAutowireCandidateResolver.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
