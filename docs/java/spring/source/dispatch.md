# DispatcherServlet：映射、适配与拦截器逆序回调

发送 POST /orders/42，正文为 `{"quantity":3}`。响应是 `{"id":42,"total":15}`。同一条路径加 X-Stop 请求头后，即使不传正文也返回 403。要判断它为什么没有变成缺少正文的 400，需要知道拦截器位于参数解析之前。

![DispatcherServlet：映射、适配与拦截器逆序回调](../../../figures/spring-dispatch.svg)

## 启动时建索引，请求时选方法

@EnableWebMvc 注册 MVC 基础设施。RequestMappingHandlerMapping 在初始化阶段识别控制器方法，建立 RequestMappingInfo 与 HandlerMethod 的映射。请求进入时匹配路径、HTTP 方法、请求内容类型和可接受的响应类型等条件。注册时完全冲突与请求时多个候选难以区分，发生在不同阶段。

进入 DispatcherServlet.doDispatch，按当前请求取得 HandlerExecutionChain。链中有被选中的处理器和适用的拦截器。HandlerMapping 负责回答“哪个方法”，HandlerAdapter 负责回答“如何调用它”。找到注解方法后，由 RequestMappingHandlerAdapter 解析参数、调用控制器并处理返回值。

## 为什么完成回调与进入顺序相反？

```text
成功    A.pre → B.pre → handler → B.post → A.post → B.end → A.end
B 拒绝  A.pre → B.pre → A.end
```

HandlerExecutionChain.applyPreHandle 在每个拦截器返回 true 后记录已经成功进入的最后位置。本例 B 主动设置 403 并返回 false，完成阶段只回调已经完成进入的 A。B 若在拒绝前取得资源，需要在自己的拒绝分支中清理。

正常返回时 applyPostHandle 按反序调用。随后进入 processDispatchResult，在同步路径中执行必要渲染与 afterCompletion。若控制器返回 ResponseBody，响应体可能已在适配器内部写出，postHandle 不适合作为统一重写 JSON 的位置。应在消息转换阶段考虑 ResponseBodyAdvice。

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/MvcTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=MvcTest#dispatch+shortCircuit test
```

测试用 webAppContextSetup 构建 MockMvc，经过实际 DispatcherServlet 和 MVC 配置。X-Stop 只是演示短路，不是鉴权方案。真实项目还要检查位于 Servlet 之前的容器过滤器和 Spring Security 链。若连 A.pre 都没有出现，异常可能发生在映射选择或更早的过滤阶段。

## 用源码断点回答 404、405 和 403

先看 getHandler 是否得到链。若路径存在但方法不支持，可能由映射层直接抛方法异常。若链存在但没有进入适配器，查看 applyPreHandle 的返回值。若进入控制器仍然没有响应，继续看返回值处理与 [异常解析](exception.md)。

## 对照源码

[DispatcherServlet](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-webmvc/src/main/java/org/springframework/web/servlet/DispatcherServlet.java) · [HandlerExecutionChain](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-webmvc/src/main/java/org/springframework/web/servlet/HandlerExecutionChain.java) · [RequestMappingHandlerMapping](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-webmvc/src/main/java/org/springframework/web/servlet/mvc/method/annotation/RequestMappingHandlerMapping.java) · [RequestMappingHandlerAdapter](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-webmvc/src/main/java/org/springframework/web/servlet/mvc/method/annotation/RequestMappingHandlerAdapter.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
