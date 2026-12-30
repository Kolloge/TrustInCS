# 七种事务传播：物理事务、挂起、保存点与最终行集

外层写 order，审计服务写 audit。内层出错后外层 catch 并写 handled。Java 方法都可以正常走到末尾，但最终数据库可能没有任何记录，也可能留下两条。先画出物理连接与保存点，再讨论注解。

![七种事务传播：物理事务、挂起、保存点与最终行集](../../../figures/spring-propagation.svg)

## 七种传播行为的选择表

在 AbstractPlatformTransactionManager.getTransaction 先看是否存在真实事务。已存在时进入 handleExistingTransaction。下表假定命令式 JDBC 管理器、可用连接与支持保存点的驱动。

| 传播 | 调用前无事务 | 调用前已有事务 |
| --- | --- | --- |
| REQUIRED | 新建 | 加入现有物理事务 |
| REQUIRES_NEW | 新建 | 挂起原事务，开启独立事务，结束后恢复 |
| NESTED | 新建 | 本例在原连接上建立保存点 |
| SUPPORTS | 无真实事务 | 参与现有事务 |
| NOT_SUPPORTED | 无真实事务 | 暂时挂起，非事务运行 |
| MANDATORY | 抛出非法事务状态异常 | 必须参与 |
| NEVER | 无真实事务 | 抛出非法事务状态异常 |

“没有真实事务”与“没有任何事务同步上下文”不能一概而论。实验用 isActualTransactionActive 判断真实事务。是否开启同步还取决于事务管理器的配置。

## 同一个失败点，为什么结果不同？

### REQUIRED：异常已经被捕获，提交仍然失败

Checkout 通过独立的 Audit 代理调用 required。内层抛出未检查异常，内层拦截器按默认策略处理失败。因为它参与的是现有物理事务，在本例默认配置下会把共享资源标成 rollback-only。外层 catch 后写 handled，但提交时只能整体回滚。外部调用者得到 UnexpectedRollbackException，重新查询为零行。

### NESTED：回到保存点以后，外层仍可提交

切换到 nested，同一个 JDBC 连接在进入内层前建立保存点。audit 的写入随保存点回滚，先前的 order 保留，外层随后写入 handled 并提交。另一个用例让外层最后主动失败，结果两行全部消失。保存点不具备独立持久性。若所选管理器不支持这种嵌套能力，应预期拒绝而非自动转成新事务。

### REQUIRES_NEW：审计已提交，订单仍能失败

这里把故障点移到外层。独立的审计写入正常提交，恢复外层连接后再抛错。测试记录 H2 会话编号，要求内外不同、返回外层后恢复到原编号。最终仅留下 audit。它适合表达允许独立成立的事实，不能拿它保证订单和明细同时提交。

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/TransactionTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=TransactionTest#requiredRollbackOnly+nestedSavepoint+outerRollbackWins+requiresNewCommits+participationRules test
```

| 方法 | 预期调用结果 | 事务外查询的标签 |
| --- | --- | --- |
| requiredRollbackOnly | 提交时报 UnexpectedRollbackException | 空 |
| nestedSavepoint | 正常结束 | handled、order |
| outerRollbackWins | 外层失败 | 空 |
| requiresNewCommits | 外层失败 | audit |
| participationRules | 参与和拒绝条件均符合上表 | 检查活跃标记 |

## 为什么生产环境可能在获取连接时卡住？

若 N 个请求都持有外层连接，又都同步等待独立连接，而池只有 N 个槽位，所有请求都可能在内层等待。额外一个连接有时能让一个请求先完成，但内层若依赖外层尚未释放的行锁，仍会出现等待环。分别检查池等待时间和数据库锁等待。测试使用不限制池大小的 DriverManagerDataSource，没有模拟实际连接池饱和。

## 对照源码

[AbstractPlatformTransactionManager](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-tx/src/main/java/org/springframework/transaction/support/AbstractPlatformTransactionManager.java) · [DefaultTransactionStatus](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-tx/src/main/java/org/springframework/transaction/support/DefaultTransactionStatus.java) · [DataSourceTransactionManager](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-jdbc/src/main/java/org/springframework/jdbc/datasource/DataSourceTransactionManager.java) · [JdbcTransactionObjectSupport](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-jdbc/src/main/java/org/springframework/jdbc/datasource/JdbcTransactionObjectSupport.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
