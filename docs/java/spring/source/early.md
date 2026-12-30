# 提前代理：如何保证注入对象和最终 Bean 是同一引用？

仅验证容器启动成功不足以证明循环依赖处理正确。假设审计通知只加在 Catalog.price 上，Pricing 内部的调用与外部直接调用必须经过同一个代理。实验同时检查代理类型、引用身份和拦截次数。

![提前代理：如何保证注入对象和最终 Bean 是同一引用？](../../../figures/spring-early.svg)

## 先约束创建顺序

测试显式允许循环引用，注册 DefaultAdvisorAutoProxyCreator 和只匹配 price 的 Advisor。Pricing 定义设为懒加载，Catalog 正常预实例化。创建 Catalog 时仍必须为字段找到 Pricing，因此会拉起后者。这样就能观察 Pricing 回头请求尚未完成的 Catalog。

### 两个名字相近的缓存，其实保存了不同东西

在 AbstractAutoProxyCreator.getEarlyBeanReference 中，earlyBeanReferences 记录缓存键与原始对象的关系，然后调用 wrapIfNecessary 得到可提前暴露的对象。DefaultSingletonBeanRegistry 的 earlySingletonObjects 则保存真正交给依赖方的引用。本例前者记的是原始目标 R，后者存的是代理 P。

初始化后再次进入 postProcessAfterInitialization。自动代理创建器从自己的记录里移除对应项，看到先前处理过的正是当前目标，就避免再包装一次。回到 doCreateBean，容器使用 getSingleton(beanName,false) 查看已经物化的早期引用。false 避免为了这一步核对而临时创建新代理。当 exposedObject 仍然等于原始 bean 时，容器采用已有的早期引用。

```text
原始对象 R → 提前包装 P → Pricing.catalog = P
初始化后的 R → 核对早期引用 → getBean(Catalog.class) = P
```

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/ProxyTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=ProxyTest#earlyProxyIdentity test
```

验证用 AopUtils.isCglibProxy、assertSame 和 calls.get() 三个断言。仅有引用相等不足以排除两边都拿到原始对象；只验证是代理也无法排除出现两个代理。最后通过 injected.price() 观察通知恰好执行一次。

## 一个容易误用的调试方式

类代理并不保证代理壳上的字段与目标实例字段相同。用目标方法或注入方持有的引用作证据，别在代理对象上直接展开私有字段就认定字段注入失败。若自定义后处理器只在初始化后包装，却没有协调提前引用，容器可能报告原始对象已注入但最终又被包装。先识别哪个处理器改变了引用，再调整设计。

## 对照源码

[AbstractAutoProxyCreator](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-aop/src/main/java/org/springframework/aop/framework/autoproxy/AbstractAutoProxyCreator.java) · [AbstractAdvisorAutoProxyCreator](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-aop/src/main/java/org/springframework/aop/framework/autoproxy/AbstractAdvisorAutoProxyCreator.java) · [AbstractAutowireCapableBeanFactory](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/AbstractAutowireCapableBeanFactory.java) · [DefaultSingletonBeanRegistry](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/DefaultSingletonBeanRegistry.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
