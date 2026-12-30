# 事务失效排查：从代理边界到异常规则

日志里明明有堆栈，数据却已经写入；另一笔订单没有向外抛出业务异常，却在提交时失败。排查这两类问题时，先还原异常从哪一层离开，以及那一层有没有事务拦截器。

![事务失效排查：从代理边界到异常规则](../../../figures/spring-rollback.svg)

## 用同一条写语句改变入口

| 调用方式 | 事务拦截器观察到的事件 | H2 最终行集 |
| --- | --- | --- |
| 代理直接调用 writeAndFail | 未检查异常穿出事务方法 | 空 |
| 非事务 self 内部直接调用 writeAndFail | 目标对象没有再次跨过代理 | write |
| 事务 swallowed 在内部捕获异常 | 外层方法正常返回，未设置回滚标记 | handled、write |

实验在第二、三种场景间清空表，避免相同主键影响后续结果。第二种的 SQL 在本例自动提交连接上完成。若调用 self 时上游原本已有事务，内部写入仍可能参与上游事务。缺失的是该次调用应有的独立拦截语义，不代表当前线程必然没有事务。

### 同样是 catch，为什么另一篇里会回滚？

swallowed 用 this 直接调用目标方法，内层没有独立的事务拦截器。传播实验中的 Audit.required 则由另一个代理处理，异常到达外层 catch 之前已经影响共享事务。两段代码看起来都有 try/catch，物理事务状态却不同。

## 默认异常规则到底匹配什么？

在 TransactionAspectSupport.completeTransactionAfterThrowing 检查 txAttr.rollbackOn。RuleBasedTransactionAttribute 会选择匹配的回滚或不回滚规则，按异常继承深度找更具体的规则。没有自定义匹配时，默认对 RuntimeException 和 Error 回滚，对受检异常通常提交。本实验没有开启全局回滚策略覆盖。

checked 与 strict 都先写一行再抛 IOException。checked 保持默认规则，strict 指定 rollbackFor=IOException.class。调用者两次都收到 IOException，事务外最终只有 checked。外部异常类型本身无法告诉你数据有没有提交。

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/TransactionTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=TransactionTest#proxyBypass+exceptionRules test
```

## 按证据定位，不先改注解

1. 记录调用方拿到的对象是否是代理，实际入口方法是否允许被所选代理拦截。类代理无法覆盖 final 方法，接口代理按接口入口分析。
2. 在事务方法内检查 isActualTransactionActive、管理器名称与数据源。多数据源项目还要验证 SQL 获取的连接是否来自同一个资源键。
3. 在拦截器处记录最后离开方法的异常类型。注意包装异常、异步任务、内层 catch 与 rollback-only 标记。
4. 在事务外查询最终数据，单独排除测试框架自动回滚造成的假象。本专题没有在测试类上加事务注解。

若业务明确需要回滚，优先让反映失败语义的异常穿过正确边界。程序化 setRollbackOnly 可以表达特殊要求，但必须定义调用者如何知道操作失败。

## 对照源码

[TransactionAspectSupport](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-tx/src/main/java/org/springframework/transaction/interceptor/TransactionAspectSupport.java) · [RuleBasedTransactionAttribute](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-tx/src/main/java/org/springframework/transaction/interceptor/RuleBasedTransactionAttribute.java) · [DefaultTransactionAttribute](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-tx/src/main/java/org/springframework/transaction/interceptor/DefaultTransactionAttribute.java) · [AnnotationTransactionAttributeSource](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-tx/src/main/java/org/springframework/transaction/annotation/AnnotationTransactionAttributeSource.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
