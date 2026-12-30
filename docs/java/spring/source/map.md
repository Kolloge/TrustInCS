# Spring 源码分析：从容器启动到订单提交

最后一件商品卖出后，第二位买家应收到 409，订单表里也不应该多一条失败记录。把这两个结果放在一起看，可以沿一次请求读懂容器做了什么：谁创建服务，谁把代理交给控制器，谁在异常离开业务方法时回滚，最后谁把它翻译成 HTTP 状态。

![Spring 源码分析：从容器启动到订单提交](../../../figures/spring-map.svg)

## 先跑一个能失败的订单用例

```sh
mvn -f labs/spring/pom.xml -Dtest=OrderFlowTest test
```

打开 [订单实验](../../../../labs/spring/src/test/java/lab/OrderFlowTest.java)。第一次请求插入订单 41，库存从 1 变成 0。第二次先插入 42，随后扣减失败并抛出 SoldOut。最终查询只剩 41。把 Sales.buy 上的事务注解移除，HTTP 409 仍有可能完全正确，数据库却留下 42。这个差异是整套专题的入口。

## 按调用顺序读

| 想回答的问题 | 文章与实验 |
| --- | --- |
| 配置类怎样变成可查找的 Bean？ | [refresh](refresh.md) → [配置类增强](config.md) → [注入候选](inject.md) → [FactoryBean](factory.md) |
| 半成品引用什么时候出现？ | [生命周期](lifecycle.md) → [三级缓存](cycle.md) → [提前代理](early.md) |
| 方法上有注解却没有执行通知？ | [JDK 与 CGLIB](proxy.md) → [拦截器链](chain.md) |
| 异常被 catch 后为什么仍回滚？ | [连接绑定](transaction.md) → [传播与保存点](propagation.md) → [失效与回滚规则](rollback.md) |
| 请求在进入控制器前就失败了？ | [分派](dispatch.md) → [参数与响应](binding.md) → [异常解析](exception.md) → [异步重分派](async.md) |
| 自定义配置如何被发现和替换？ | [真实启动](launch.md) → [候选清单](imports.md) → [条件与绑定](conditions.md) |
| HTTP 与数据库的结果能否对上？ | [完整下单实验](order-flow.md) |

## 源码版本与观察方法

实验以 JDK 21、Spring Framework 6.2.6 和 Spring Boot 3.4.5 为基线。文章末尾的类名指向固定版本的 Java 文件。Boot 修改了部分框架默认设置，比如循环引用策略。先确定自己是在直接创建 Framework 容器，还是通过 SpringApplication 启动。

- **看定义**。在工厂后处理阶段记录 beanName、定义来源和 scope。别在断点表达式里随手执行 getBean，它可能提前实例化目标。
- **看身份**。用 assertSame 比较注入对象与最终暴露对象，用 AopUtils 判断代理类型。两个对象打印相同业务字段不代表引用相同。
- **看边界**。把 SQL 会话、代理调用和 HTTP 响应分别记录。异常日志、状态码、表里的最终行数回答的是三个不同的问题。

全套测试通过 `mvn -f labs/spring/pom.xml test` 运行。数据库用内存 H2，MVC 使用真实 WebApplicationContext 与 MockMvc，不监听网络端口。JDBC 保存点、线程绑定和 Spring AOP 的结论有明确前提，不能直接套到 JPA、响应式事务或 AspectJ 编织。

---

[实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
