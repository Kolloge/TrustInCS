# 异常解析链：为什么参数错误被错误地返回成 422？

最初给全局 Advice 写了一个处理 IllegalArgumentException 的方法。业务规则“数量必须为正”得到预期的 422，但把路径从 /orders/42 改为 /orders/x，测试也收到了 422。控制器还没执行，为什么会触发业务错误处理？

![异常解析链：为什么参数错误被错误地返回成 422？](../../../figures/spring-exception.svg)

## 异常链中的 cause 也能匹配

路径转换失败时，外层通常是 MethodArgumentTypeMismatchException。沿 cause 往下找，可能遇到 NumberFormatException，它继承 IllegalArgumentException。Spring MVC 的异常处理方法可以沿原因链查找匹配。宽泛的处理器可能截获本应按框架标准规则返回的请求错误。

实验改用业务专属 InvalidQuantity。只有输入对象已构造成功、进入控制器且数量不合法时才抛出它。于是损坏的输入仍得到 400，业务拒绝得到 422。422 是示例 API 的约定，没有要求所有服务都使用这套映射。

## 从 processHandlerException 跟踪返回值

DispatcherServlet 在分派结果处理中交给 HandlerExceptionResolver。默认 MVC 配置下，先关注 ExceptionHandlerExceptionResolver 对控制器局部处理器和适用 Advice 的选择，再看 ResponseStatusExceptionResolver 与 DefaultHandlerExceptionResolver。自定义配置可改变解析链。

| 解析器返回值 | 含义 |
| --- | --- |
| null | 没有解决，继续交给下一个解析器 |
| 空 ModelAndView | 已处理，例如直接写入 ResponseEntity |
| 带视图的 ModelAndView | 由后续渲染逻辑生成响应 |

多个 Advice 之间先考虑适用范围和顺序。一个高优先级 Advice 对原因异常的匹配，可能先于较低优先级 Advice 对外层异常的处理。要复现这类冲突，应同时保留异常层级、声明位置和处理器顺序。

## 为什么 afterCompletion 的异常参数是 null？

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/MvcTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=MvcTest#exceptionResolution+bindingAndNegotiation test
```

输入 quantity=0 时，执行轨迹为 A.pre、B.pre、handler、B.end:true、A.end:true。控制器抛错使正常 postHandle 被跳过。异常已被处理器转换为 422，因此本例 afterCompletion 收到的 error 为 null，但 MvcResult.getResolvedException 仍能观察到 InvalidQuantity。

仅靠 afterCompletion 的异常参数统计错误会漏掉这类失败。把 HTTP 状态码、业务结果与未处理异常分开记录。若响应已经提交，新的异常处理器也未必能重写正文，尤其要对流式输出单独测试。

## 对照源码

[DispatcherServlet](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-webmvc/src/main/java/org/springframework/web/servlet/DispatcherServlet.java) · [ExceptionHandlerExceptionResolver](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-webmvc/src/main/java/org/springframework/web/servlet/mvc/method/annotation/ExceptionHandlerExceptionResolver.java) · [DefaultHandlerExceptionResolver](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-webmvc/src/main/java/org/springframework/web/servlet/mvc/support/DefaultHandlerExceptionResolver.java) · [ServletInvocableHandlerMethod](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-webmvc/src/main/java/org/springframework/web/servlet/mvc/method/annotation/ServletInvocableHandlerMethod.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
