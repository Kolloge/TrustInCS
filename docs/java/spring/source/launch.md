# SpringApplication.run：命令行配置、Runner 与就绪事件

应用已经完成 refresh，为什么还可能启动失败？实验在真实的 SpringApplication 上注册 ApplicationRunner，同时记录 ApplicationStartedEvent 和 ApplicationReadyEvent。把三个时刻区分开，才能解释“Bean 已经可用”和“启动任务已经完成”的差别。

![SpringApplication.run：命令行配置、Runner 与就绪事件](../../../figures/spring-launch.svg)

## 对照 SpringApplication.run 的局部变量

测试显式选择 WebApplicationType.NONE。虽然依赖里存在 Servlet 和 Spring MVC 类，程序不会尝试启动 Web Server。入口 Launch 是普通配置类，测试这条启动链时不依赖自动配置扫描。

1. 构造 ApplicationArguments，保存命令行选项与普通参数。prepareEnvironment 组织属性源和配置环境。本例的默认属性 shipping.region=fallback 与命令行参数发生竞争。
2. createApplicationContext 选择上下文类型，prepareContext 将环境和初始定义带入容器。随后 refreshContext 进入 [Spring Framework 的 refresh](refresh.md)。
3. 容器已完成刷新，发布 started 阶段事件，再调用 Runner。业务启动任务完成后，正常路径才会发布 ready 阶段事件。不要把日志中显示的某一行启动耗时当成全部 Runner 的耗时。

## 两个入口观察同一个参数

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/BootTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=BootTest#realLaunch test
```

ApplicationArguments.containsOption 用来确认命令行确实含有 shipping.region。Environment.getProperty 取得属性源合并后的有效值。测试同时验证两者及 `started → runner → ready` 的事件轨迹。刻意提供同名默认值可以防止“刚好读到了错误来源的相同值”。

试着禁用命令行属性写入环境，用 app.setAddCommandLineProperties(false) 后重跑。Runner 的参数集合仍然能见到传入选项，而环境从其他属性源中解析。若本机另有同名环境变量、配置文件或系统属性，先观察 PropertySources 的名称与顺序，再判断应该读到哪个值。

## 启动失败和就绪状态

在 Runner 里模拟抛出异常，确认 run 无法正常返回并检查有没有 ready 事件。不要把不可重入的数据导入直接挂在启动流程中。多个副本同时启动时，Runner 每个实例都会运行，已提交的导入也不会因另一个启动任务失败而自动撤回。

Boot 应用就绪事件和实际接入流量的时刻仍可能存在差异，外部负载均衡、探针和注册中心各有状态。若要定位首次请求失败，按事件时间、依赖预热完成时间与流量接入时间分开记录。

## 对照源码

[SpringApplication](https://github.com/spring-projects/spring-boot/blob/v3.4.5/spring-boot-project/spring-boot/src/main/java/org/springframework/boot/SpringApplication.java) · [SpringApplicationRunListeners](https://github.com/spring-projects/spring-boot/blob/v3.4.5/spring-boot-project/spring-boot/src/main/java/org/springframework/boot/SpringApplicationRunListeners.java) · [ApplicationRunner](https://github.com/spring-projects/spring-boot/blob/v3.4.5/spring-boot-project/spring-boot/src/main/java/org/springframework/boot/ApplicationRunner.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
