# 三级缓存与循环依赖：沿 A → B → A 推演对象状态

Catalog 需要 Pricing，Pricing 又需要 Catalog。允许提前引用时，字段相互依赖的单例可以完成创建。把它们改成两个只有构造器参数的 record，即便保持同一开关，容器仍然失败。关键在于第二次请求 Catalog 时，是否已经存在可以发布的原始实例。

![三级缓存与循环依赖：沿 A → B → A 推演对象状态](../../../figures/spring-cycle.svg)

## 三张表分别保存什么？

以下使用常见的“一级、二级、三级”叫法。它们在 DefaultSingletonBeanRegistry 中职责不同，不是一套按热度逐级淘汰的缓存。

| 字段 | 值 | 生命周期 |
| --- | --- | --- |
| singletonObjects | 已正式注册的共享对象 | 常规查找优先命中 |
| earlySingletonObjects | 已经取出的早期引用，可能是代理 | 同一次创建中供重复依赖复用 |
| singletonFactories | 能按需给出早期引用的 ObjectFactory | 没有发生反向查找时可能根本不会调用 |

另有 singletonsCurrentlyInCreation 用于标识正在创建的名称。未命中一级并不意味着任何线程都能从三级取得引用。getSingleton(beanName, allowEarlyReference) 还检查创建状态和是否允许触发工厂。Spring 6.2.6 有专门的单例锁协调和竞争时的复查分支，不能把三次 Map.get 拼成等价实现。

## 只跟踪 Catalog 这一行

| 时刻 | 一级 | 二级 | 三级 |
| --- | --- | --- | --- |
| 进入创建，构造器还没有返回 | 空 | 空 | 空 |
| 已实例化，准备填充属性 | 空 | 空 | 给出早期引用的工厂 |
| 创建 Pricing，反向查找 Catalog | 空 | 引用 E | 工厂已移除 |
| Pricing 已返回，Catalog 完成初始化 | 尚未正式发布 | 可拿 E 做身份核对 | 空 |
| addSingleton 完成 | 最终引用 | 清除 | 清除 |

在 doCreateBean 搜索 earlySingletonExposure。普通路径需要单例、允许循环引用、正在进行该单例的创建。满足时，addSingletonFactory 捕获原始实例并推迟调用 getEarlyBeanReference。第二次查找经 getSingleton 触发工厂，后续查找复用同一份早期引用。若没有反向依赖，工厂可能直接在正式发布时清理。

### 为什么不能只提前塞入原始对象？

如果最终对象要经 AOP 包装，Pricing 持有原始对象而其他调用者持有代理，就会发生部分调用绕过通知的问题。工厂把“是否创建提前代理”的决策推迟到确实需要早期引用的时候。[下一篇](early.md) 验证两个引用的身份与实际拦截次数。三张表仍不能保证提前拿到的对象已经完成初始化。

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/ProxyTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=ProxyTest#cycles test
```

实验使用直接创建的 Framework 容器，显式切换 setAllowCircularReferences。断言三种情况：允许时字段环成功，禁止时字段环失败，允许时纯构造器环仍失败。后两种预期出现 BeanCurrentlyInCreationException，它常被外层 UnsatisfiedDependencyException 包裹。

## 修复要改变依赖关系

Boot 3.4 默认不允许循环引用。即便显式启用，也无法在构造器执行前拿到原始实例。prototype 也不能依赖这个单例机制。先检查 Catalog 与 Pricing 是否共同依赖一条本可独立的报价规则，优先把它提取出来。若确实需要延迟查找，使用 ObjectProvider 后要保证第一次 getObject 不再发生在同一条创建链中。

## 对照源码

[DefaultSingletonBeanRegistry](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/DefaultSingletonBeanRegistry.java) · [AbstractAutowireCapableBeanFactory](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/AbstractAutowireCapableBeanFactory.java) · [AbstractBeanFactory](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/AbstractBeanFactory.java) · [ConstructorResolver](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/ConstructorResolver.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
