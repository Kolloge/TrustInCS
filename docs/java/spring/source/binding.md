# MVC 参数解析与响应协商：400、405、406、415 从哪来？

实验的控制器同时接收路径变量、带默认值的查询参数和 JSON 正文。三者最终都是 Java 参数，却有不同的数据来源和转换路径。看到 400 时先确认是哪一个解析器失败，不能只检查 JSON。

![MVC 参数解析与响应协商：400、405、406、415 从哪来？](../../../figures/spring-binding.svg)

## 在进入业务方法之前

RequestMappingHandlerAdapter.invokeHandlerMethod 准备 WebDataBinderFactory、模型与调用包装对象。InvocableHandlerMethod.getMethodArgumentValues 按参数逐个寻找解析器。HandlerMethodArgumentResolverComposite 可以缓存一个方法参数适用的解析器，缓存的不是上一次请求的参数值。

- **路径 id**。从请求中已有的 URI 模板变量取字符串，按 long 转换。路径 x 能匹配普通占位符，但转换失败。若把路径改成仅接受数字的正则，可能在映射阶段就无法匹配。
- **查询 price**。本例缺少参数时使用注解默认字符串 5，再绑定为 int。请求显式给出 price=7 时，三件商品应得到 21。
- **正文 Input**。RequestResponseBodyMethodProcessor 根据目标类型和 Content-Type 查找可读消息转换器。JSON 解析由 Jackson 完成，正文损坏时甚至还没有进入控制器。这里只检查 quantity 的业务规则，没有启用额外 Bean Validation。

## 响应写出也有一次选择

返回 Receipt 后，返回值处理器负责把对象交给适合的 HttpMessageConverter。可用类型受到映射 produces、请求 Accept 和转换器写入能力共同约束。示例显式限定 application/json，客户端只接受 XML 时，映射匹配阶段就可能拒绝请求。不要假定所有 406 都发生在返回值序列化阶段。

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/MvcTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=MvcTest#bindingAndNegotiation+dispatch test
```

| 唯一变化 | 状态 | 方法体是否执行 |
| --- | --- | --- |
| POST /orders/42，quantity=3 | 200 | 是，结果 total=15 |
| POST /orders/x | 400 | 否，路径类型不符 |
| JSON 只有左花括号 | 400 | 否，无法读取正文 |
| Content-Type 为 text/plain | 415 | 否，consumes 不匹配 |
| Accept 只有 application/xml | 406 | 否，produces 不匹配 |
| GET /orders/42 | 405 | 否，方法不匹配 |

前两个 400 可以通过 MvcResult.getResolvedException 进一步区分。为定位一次线上问题，保留请求方法、路径模式、Content-Type、Accept 与异常类型，避免把含个人信息的整个正文打进日志。

## 对照源码

[InvocableHandlerMethod](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-web/src/main/java/org/springframework/web/method/support/InvocableHandlerMethod.java) · [HandlerMethodArgumentResolverComposite](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-web/src/main/java/org/springframework/web/method/support/HandlerMethodArgumentResolverComposite.java) · [RequestResponseBodyMethodProcessor](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-webmvc/src/main/java/org/springframework/web/servlet/mvc/method/annotation/RequestResponseBodyMethodProcessor.java) · [AbstractMessageConverterMethodProcessor](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-webmvc/src/main/java/org/springframework/web/servlet/mvc/method/annotation/AbstractMessageConverterMethodProcessor.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
