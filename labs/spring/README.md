# Spring 源码实验室

[专题文章](../../docs/java/spring/source/map.md) · [依赖版本](pom.xml) · [订单贯通测试](src/test/java/lab/OrderFlowTest.java)

## 复现环境

在仓库根目录使用 JDK 21 和 Maven 3.9。首次构建需要从 Maven Central 或可用的 Maven 镜像解析依赖。使用 Boot 3.4.5 依赖清单对齐 Spring Framework 6.2.6。工程只包含测试源码，使用 MockMvc 和临时 H2 数据库，无需启动服务器、外部数据库或 Docker。

```sh
mvn -version
mvn -B -f labs/spring/pom.xml clean test
```

预期运行 29 个测试。循环依赖与不合法属性等反例有意触发上下文启动异常，日志可能有 WARN。以测试退出码和 target/surefire-reports 中各测试结果为准。H2 测试每次创建独立内存库并关闭，事务结果在代理返回或抛错后查询，不用测试层自动回滚。不要把测试 DataSource 替换成已有业务库。

## 按方法调试

在 IDE 里以 Maven 工程引入 labs/spring/pom.xml，下载对应版本源码。点击下表类名打开测试，或将选择器放进下方命令。多个方法用加号连接。

```sh
mvn -f labs/spring/pom.xml -Dtest=TransactionTest#requiredRollbackOnly+nestedSavepoint test
```

| 专题 | 源码 | Surefire 选择器 |
| --- | --- | --- |
| [IoC 启动：refresh 何时把定义变成单例？](../../docs/java/spring/source/refresh.md) | [ContainerTest](src/test/java/lab/ContainerTest.java) | `ContainerTest#definitionsBeforeInstances` |
| [配置类增强：两个 @Bean 方法为何返回不同对象？](../../docs/java/spring/source/config.md) | [ContainerTest](src/test/java/lab/ContainerTest.java) | `ContainerTest#configurationModes` |
| [依赖注入：从 DependencyDescriptor 到候选消歧](../../docs/java/spring/source/inject.md) | [ContainerTest](src/test/java/lab/ContainerTest.java) | `ContainerTest#resolveCandidates` |
| [FactoryBean：一个名字怎样指向工厂和产品？](../../docs/java/spring/source/factory.md) | [ContainerTest](src/test/java/lab/ContainerTest.java) | `ContainerTest#factoryAndProduct` |
| [Bean 生命周期：从构造、注入到销毁回调](../../docs/java/spring/source/lifecycle.md) | [ContainerTest](src/test/java/lab/ContainerTest.java) | `ContainerTest#initAndDestroy` |
| [三级缓存与循环依赖：沿 A → B → A 推演对象状态](../../docs/java/spring/source/cycle.md) | [ProxyTest](src/test/java/lab/ProxyTest.java) | `ProxyTest#cycles` |
| [提前代理：如何保证注入对象和最终 Bean 是同一引用？](../../docs/java/spring/source/early.md) | [ProxyTest](src/test/java/lab/ProxyTest.java) | `ProxyTest#earlyProxyIdentity` |
| [AOP 代理选择：JDK、CGLIB、final 与自调用](../../docs/java/spring/source/proxy.md) | [ProxyTest](src/test/java/lab/ProxyTest.java) | `ProxyTest#proxyBoundaries+finalMethod` |
| [Advisor 与拦截器链：proceed 如何控制调用和异常？](../../docs/java/spring/source/chain.md) | [ProxyTest](src/test/java/lab/ProxyTest.java) | `ProxyTest#interceptorChain` |
| [事务调用链：代理如何把 JDBC 连接绑定到当前线程？](../../docs/java/spring/source/transaction.md) | [TransactionTest](src/test/java/lab/TransactionTest.java) | `TransactionTest#connectionAndCallbacks` |
| [七种事务传播：物理事务、挂起、保存点与最终行集](../../docs/java/spring/source/propagation.md) | [TransactionTest](src/test/java/lab/TransactionTest.java) | `TransactionTest#requiredRollbackOnly+nestedSavepoint+outerRollbackWins+requiresNewCommits+participationRules` |
| [事务失效排查：从代理边界到异常规则](../../docs/java/spring/source/rollback.md) | [TransactionTest](src/test/java/lab/TransactionTest.java) | `TransactionTest#proxyBypass+exceptionRules` |
| [DispatcherServlet：映射、适配与拦截器逆序回调](../../docs/java/spring/source/dispatch.md) | [MvcTest](src/test/java/lab/MvcTest.java) | `MvcTest#dispatch+shortCircuit` |
| [MVC 参数解析与响应协商：400、405、406、415 从哪来？](../../docs/java/spring/source/binding.md) | [MvcTest](src/test/java/lab/MvcTest.java) | `MvcTest#bindingAndNegotiation+dispatch` |
| [异常解析链：为什么参数错误被错误地返回成 422？](../../docs/java/spring/source/exception.md) | [MvcTest](src/test/java/lab/MvcTest.java) | `MvcTest#exceptionResolution+bindingAndNegotiation` |
| [异步 MVC：Callable 返回之后的第二次分派](../../docs/java/spring/source/async.md) | [MvcTest](src/test/java/lab/MvcTest.java) | `MvcTest#redispatch` |
| [SpringApplication.run：命令行配置、Runner 与就绪事件](../../docs/java/spring/source/launch.md) | [BootTest](src/test/java/lab/BootTest.java) | `BootTest#realLaunch` |
| [Boot 自动配置：从 imports 文件追到 BeanDefinition](../../docs/java/spring/source/imports.md) | [BootTest](src/test/java/lab/BootTest.java) | `BootTest#discoversImports` |
| [条件装配与属性绑定：退让、缺类和启动失败](../../docs/java/spring/source/conditions.md) | [BootTest](src/test/java/lab/BootTest.java) | `BootTest#conditionalMatrix+userOverride+invalidBinding` |
| [贯通实战：从 POST /buy 到回滚后的订单表](../../docs/java/spring/source/order-flow.md) | [OrderFlowTest](src/test/java/lab/OrderFlowTest.java) | `OrderFlowTest#httpToCommit` |

## 哪些边界由实验覆盖

- Spring AOP 使用代理模式，事务用 DataSourceTransactionManager。保存点行为不能直接推广到所有 JPA 提供者。
- MVC 用 WebApplicationContext 和 MockMvc 运行请求分派，未覆盖网络、反向代理或实际 Servlet 容器超时。
- Boot 的候选发现依赖 [测试资源清单](src/test/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports)。只运行显式导入的条件测试不能验证打包后的自动发现。
