# 贯通实战：从 POST /buy 到回滚后的订单表

同一 SKU 只有一件库存。两位客户先后下单，接口分别返回 201 和 409。只检查响应码还不能证明系统正确：第二次请求可能在扣减失败之前就把订单记录提交了。本例故意先写订单再减库存，让回滚结果可以直接检查。

![贯通实战：从 POST /buy 到回滚后的订单表](../../../figures/spring-order-flow.svg)

## 一次启动，两个切面

OrderFlowTest 用 AnnotationConfigWebApplicationContext 注册 App。EnableWebMvc 建立请求映射与适配器，EnableTransactionManagement 使 Sales.buy 参与事务代理。App 使用 proxyBeanMethods=false，Endpoint 通过方法参数接收 Sales，没有直接调用工厂方法。

实验在构建 MockMvc 之前断言真正注入到控制器的 sales 是 AOP 代理。即使容器里另有一个正确代理，只要 Endpoint 使用手工 new 出来的 Sales，运行结果仍可能错误。这里优先检查调用边界上的那份引用。

## 让数据库判断能否扣减

```sql
INSERT INTO orders(id) VALUES (?);
UPDATE stock SET n=n-1 WHERE sku=7 AND n>0;
```

第二条语句把余额条件与扣减合并在同一次更新里。主键 sku 确定至多一行。影响一行表示成功；零行时抛出 SoldOut。实验固定提前创建了 sku=7，因此零行可解释为已售罄，真实系统还应区分 SKU 不存在。

| 阶段 | 订单记录 | 库存 | 可观察结果 |
| --- | --- | --- | --- |
| 建表后 | 空 | 1 | 已知基线 |
| buy/41 完成 | 41 | 0 | HTTP 201 |
| buy/42 内部写入后 | 事务内暂时包含 42 | 0 | 条件更新影响 0 行 |
| SoldOut 穿过代理 | 最终只剩 41 | 0 | HTTP 409 |

## 异常在什么时刻成为 HTTP 409？

SoldOut 是未检查异常。它先离开 Sales 目标方法，事务拦截器触发回滚，再传播到 MVC。异常类的 ResponseStatus 注解为 MVC 提供了状态映射。事务层决定是否回滚，MVC 层决定怎样响应，两者使用不同机制。

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/OrderFlowTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=OrderFlowTest#httpToCommit test
```

实验没有在测试方法外包一层测试事务。两次同步请求都完成后，直接查询 orders 和 stock。数据库是每例隔离的 H2，测试结束显式关闭。图中间的临时行是按事务语义推导，程序断言的是两次响应和最终行集。

## 三次改动，定位三种错误

1. 只移除 Sales.buy 上的事务注解。代理断言会先失败；若为观察数据暂时跳过该断言，第二笔 insert 可能在自动提交下保留。
2. 保留事务，把 SoldOut 改成返回 false，调用方自行映射 409。若没有显式回滚，事务可能照常提交，说明 HTTP 错误本身不控制数据库。
3. 用相同订单号再提交一次。主键冲突会发生在库存判断之前，不会自动得到本例的 SoldOut。幂等协议需要核对同一请求号对应的载荷和已有处理结果。

本例没有模拟并发抢购、网络重发或跨库消息。需要进一步验证时，接着跑 [MySQL 双会话实验](../../../database/MySQL/MySQL-base-one.md) 与 [订单消息回放](../../../distributed/replay.md)。

## 对照源码

[DispatcherServlet](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-webmvc/src/main/java/org/springframework/web/servlet/DispatcherServlet.java) · [TransactionInterceptor](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-tx/src/main/java/org/springframework/transaction/interceptor/TransactionInterceptor.java) · [DataSourceTransactionManager](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-jdbc/src/main/java/org/springframework/jdbc/datasource/DataSourceTransactionManager.java) · [JdbcTemplate](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-jdbc/src/main/java/org/springframework/jdbc/core/JdbcTemplate.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
