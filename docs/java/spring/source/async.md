# 异步 MVC：Callable 返回之后的第二次分派

控制器返回 Callable 后，跟踪日志里出现两次 preHandle。是客户端重发，还是同一请求分派了两次？用 MockMvc 把两段分派拆开，分别检查异步标志和回调轨迹。

![异步 MVC：Callable 返回之后的第二次分派](../../../figures/spring-async.svg)

## 第一次分派把计算交出去

返回值处理器识别 Callable，交给 WebAsyncManager.startCallableProcessing。它建立异步请求状态，将任务提交给执行器。首次分派发现并发处理已启动，就不再经过普通的 postHandle 和 afterCompletion 路径。支持异步的拦截器收到 afterConcurrentHandlingStarted，适合清理与当前请求线程绑定的状态。

示例的 Callable 只返回 ready，有可能很快完成。图表示分派之间的逻辑依赖，不要求任务一定在首次分派回调结束后才开始运行。工作线程可能已经计算完毕，而容器仍在结束第一次分派。

## 第二次分派如何避免再执行一次原方法？

异步结果设置后触发 dispatch。进入 RequestMappingHandlerAdapter.invokeHandlerMethod，检查 WebAsyncManager 是否已有 concurrentResult。如果有，就取出结果和此前保存的处理上下文，用结果包装路径继续普通返回值处理。再次经过拦截器并不意味着原控制器方法再次提交了相同业务任务。

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/MvcTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=MvcTest#redispatch test
```

| 阶段 | 实验中的回调 |
| --- | --- |
| 第一次 perform | A.pre → B.pre → B.async → A.async |
| asyncDispatch | A.pre → B.pre → B.post → A.post → B.end → A.end |

第一轮必须先断言 asyncStarted。测试清空第一次的 trace 仅为分开核对两段结果。第二次显式调用 asyncDispatch 后，才检查最终 HTTP 200 和正文 ready。MockMvc 不验证真实容器的网络超时、连接断开或线程池容量。

## 异步边界上的三个故障点

- 只在 afterCompletion 清理 ThreadLocal，原始线程可能在请求完成前就已经回到池里。结合 [线程复用实验](../../concurrent/thread/java-thread-threadlocal.md) 检查。
- 同一请求的两次 preHandle 若重复扣减额度，异步请求会被计费两次。用请求级状态区分首次分派和再次分派。
- 原线程的 JDBC 事务不会跟随 Callable 自动迁移。让实际工作在线程内调用受管事务服务，在任务自身的执行边界开启事务。

## 对照源码

[DispatcherServlet](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-webmvc/src/main/java/org/springframework/web/servlet/DispatcherServlet.java) · [WebAsyncManager](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-web/src/main/java/org/springframework/web/context/request/async/WebAsyncManager.java) · [CallableMethodReturnValueHandler](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-webmvc/src/main/java/org/springframework/web/servlet/mvc/method/annotation/CallableMethodReturnValueHandler.java) · [RequestMappingHandlerAdapter](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-webmvc/src/main/java/org/springframework/web/servlet/mvc/method/annotation/RequestMappingHandlerAdapter.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
