# 事务调用链：代理如何把 JDBC 连接绑定到当前线程？

同一个业务方法先插入订单，再调用两次 JdbcTemplate 查询数据库会话 ID。两次查询必须使用同一物理事务。方法同时提交了一个线程池任务，新线程却看不到原事务。原因在于命令式 JDBC 事务把连接与执行线程关联，注解并没有作为方法参数传到下游。

![事务调用链：代理如何把 JDBC 连接绑定到当前线程？](../../../figures/spring-transaction.svg)

## 事务从哪里开始？

1. EnableTransactionManagement 在代理模式下引入事务基础设施。Advisor 通过事务属性源判断方法是否匹配，TransactionInterceptor.invoke 进入 invokeWithinTransaction。这里要核对实际 Method 和目标类，接口与实现上的元数据可能不同。
2. TransactionAspectSupport 解析 TransactionAttribute 并选取事务管理器。普通同步路径在目标方法前调用 createTransactionIfNecessary。是否新建物理事务要等管理器检查现有事务与传播行为后才能决定。
3. AbstractPlatformTransactionManager.getTransaction 调用具体管理器的 doGetTransaction。DataSourceTransactionManager 查找现有 ConnectionHolder。需要新事务时，doBegin 获取连接、应用必要的隔离设置、在需要时关闭自动提交，并将资源持有者绑定到当前线程。

## 为什么 JdbcTemplate 会拿到那条连接？

沿 JdbcTemplate 的 execute 跟到 DataSourceUtils.getConnection。以匹配的 DataSource 为资源键查找当前线程的连接持有者。在本实验的 DriverManagerDataSource 上，绕开 DataSourceUtils 直接调用 dataSource.getConnection 会取得另一条连接，不能因为数据库 URL 相同就推断它属于当前事务。使用事务感知数据源代理时应再核对包装行为。

实验中用 `select session_id()` 连续读取 H2 会话标识，并检查 hasResource。两个 ID 相同只是连接层的佐证，还要结合事务活跃标记、代理调用和最终提交结果。在线程池里检查 isActualTransactionActive 得到 false，主线程等待 Future 并不会把资源绑定复制给工作者。

## 从目标方法返回到调用方收到结果

```text
method → before → after → status=0 → caller
```

method 在业务方法结束前写入。before 代表 beforeCommit，after 代表 afterCommit，0 是 STATUS_COMMITTED。实际流程中还有 beforeCompletion 和最终清理。调用者只有在代理完成提交路径之后才加入 caller。

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/TransactionTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=TransactionTest#connectionAndCallbacks test
```

### 提交后回调抛错会怎样？

把 afterCommit 改为抛出运行时异常，检查调用者看到的异常，再从事务外查询 journal。数据库提交可能已经完成。若把回调中的错误简单解释为“订单没写入”，重试就可能重复下单。需要持久可靠的外部动作时，把待发送记录放进同一事务，参见 [Outbox 实验](../../../distributed/replay.md)。

本篇只讨论 DataSourceTransactionManager 的命令式路径。响应式事务依赖其他上下文机制。不要把一个 JDBC Connection 手动复制给多个线程来模拟事务传播。

## 对照源码

[TransactionInterceptor](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-tx/src/main/java/org/springframework/transaction/interceptor/TransactionInterceptor.java) · [TransactionAspectSupport](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-tx/src/main/java/org/springframework/transaction/interceptor/TransactionAspectSupport.java) · [AbstractPlatformTransactionManager](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-tx/src/main/java/org/springframework/transaction/support/AbstractPlatformTransactionManager.java) · [DataSourceTransactionManager](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-jdbc/src/main/java/org/springframework/jdbc/datasource/DataSourceTransactionManager.java) · [DataSourceUtils](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-jdbc/src/main/java/org/springframework/jdbc/datasource/DataSourceUtils.java) · [TransactionSynchronizationManager](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-tx/src/main/java/org/springframework/transaction/support/TransactionSynchronizationManager.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
