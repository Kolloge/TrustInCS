# Advisor 与拦截器链：proceed 如何控制调用和异常？

订单服务有两条通知：最外层记录耗时，内层拒绝 write。直接调用 write 被拦住，调用 submit 却成功返回 saved。要解释这个反例，先看哪些拦截器进入本次链条，再看哪一步决定是否继续。

![Advisor 与拦截器链：proceed 如何控制调用和异常？](../../../figures/spring-chain.svg)

## 从 Advisor 到运行时链条

Pointcut 描述适用的类和方法，Advice 表示要执行的行为，Advisor 将匹配条件与通知组合起来。自动代理创建器需要先找到候选 Advisor，再确定哪些适用于当前 Bean。实验直接用 ProxyFactory.addAdvice 注册两个 MethodInterceptor，以排除扫描和排序对结果的干扰。

DefaultAdvisorChainFactory 会考虑 ClassFilter、MethodMatcher 及通知适配。仅凭方法签名不能决定的匹配，还会保留运行时参数检查。AdvisedSupport 可以缓存方法对应的链条。缓存的是调用规则，不是业务方法执行结果；依赖本次参数的动态判断仍需执行。

## 在 proceed 里跟踪游标

ReflectiveMethodInvocation 的 currentInterceptorIndex 从 -1 开始。每次 proceed 推进到下一项。若已到链尾，进入目标调用。动态匹配不通过时跳到下一项。外层拦截器停在调用 proceed 的位置，直到下游返回或抛错，因而收尾动作按调用栈反向执行。

```text
proxy.write()  → start → denied → end → 调用者得到异常
proxy.submit() → start → pass   → 目标内部 write → end
```

拒绝分支没有调用 proceed，目标方法就不会执行。计时器把 end 放在 finally 里，所以拒绝路径也有结束记录。若把 end 放到正常 return 前，失败样本就会从耗时统计里消失。

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/ProxyTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=ProxyTest#interceptorChain test
```

### 为什么通知顺序会改变数据库结果？

假设异常转换通知位于事务拦截器内部，把异常捕获并返回默认值。事务拦截器观察到正常返回，若没有 rollback-only 标记就可能提交。若异常转换在事务外层，内部事务拦截器先处理异常，外部再决定响应。阅读实际项目要检查最终 Advisor 顺序，而非只看注解书写顺序。

对权限类通知，给断言加上“业务方法没有执行”的证据。当前实验的 submit 绕过内部 write 拦截，说明只给低层方法加保护并不覆盖每条入口。把保护放在每个对外用例边界，再用真实入口做回归。

## 对照源码

[DefaultAdvisorChainFactory](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-aop/src/main/java/org/springframework/aop/framework/DefaultAdvisorChainFactory.java) · [ReflectiveMethodInvocation](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-aop/src/main/java/org/springframework/aop/framework/ReflectiveMethodInvocation.java) · [AdvisedSupport](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-aop/src/main/java/org/springframework/aop/framework/AdvisedSupport.java) · [AbstractAdvisorAutoProxyCreator](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-aop/src/main/java/org/springframework/aop/framework/autoproxy/AbstractAdvisorAutoProxyCreator.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
