# 条件装配与属性绑定：退让、缺类和启动失败

运费模块只在 JSON 依赖存在且显式启用时工作。用户可以提供自己的 Quote。现在启动后没有 defaultQuote，需要先区分类级条件没有通过、用户已有替代品，还是创建默认对象时绑定失败。

![条件装配与属性绑定：退让、缺类和启动失败](../../../figures/spring-conditions.svg)

## 从配置类的声明读约束

打开 [ShippingAutoConfiguration.java](../../../../labs/spring/src/test/java/lab/ShippingAutoConfiguration.java)。类上按名称检查 ObjectMapper，并用 ConditionalOnProperty 指定 shipping.enabled 的 havingValue 为 true。方法上的 ConditionalOnMissingBean 没有显式传类型，此时返回类型 Quote 提供了判断目标。

默认方法接收 Options，后者是标有 ConfigurationProperties 的 record，经 EnableConfigurationProperties 注册。方法参数与返回值分别承担入参绑定与产品类型声明。若把返回类型改成 Object，容器早期可见的类型信息会改变，按类型退让与查找都需要重新验证。

## 只改一个输入的五组对照

| 输入变化 | 应观察到什么 | 对应路径 |
| --- | --- | --- |
| 没有 enabled | 无 Quote | 属性条件未匹配 |
| 开启，region=east，fee=12 | 默认 Quote(east,12) | 默认工厂方法执行 |
| 开启，但隐藏 Jackson | 无 Quote | 类级条件未匹配 |
| 开启，用户声明 Quote(west,3) | 只有用户对象 | 方法级条件退让 |
| 开启，fee=free | 上下文启动失败 | 绑定 int 失败 |

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/BootTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=BootTest#conditionalMatrix+userOverride+invalidBinding test
```

FilteredClassLoader 模拟可选依赖不可见。用户对象通过 withBean 在自动配置之前注册。测试不仅断言产品数量，也检查名称 defaultQuote 不存在，并读取报告键 `lab.ShippingAutoConfiguration#defaultQuote`。这能排除默认方法也创建了对象、只是另一个 Bean 被优先注入的可能。

## 匹配报告告诉不了你的事

配置条件通过后，Binder 还要按照配置属性名称、目标类型和转换器构造 Options。字符串 free 不能转为 int。此时不能用“缺少 Bean”结束排查，应沿依赖创建异常追踪到最具体的绑定错误。不要在报告中输出完整配置值，尤其是含凭据的属性。

### 可选依赖如何隔离？

若某个 Bean 方法直接把可能不存在的类写进方法签名，类加载或反射检查可能在你预期的条件判断前就需要解析类型。把相关方法放进单独受类级条件保护的配置类，使用缺类测试验证整个宿主应用仍能启动。

本例只验证属性开关、类型退让和基本转换。费用为负等业务非法值仍可能成功完成整数转换。需要另加范围校验，并明确缺失属性是拒绝启动还是应用默认值。

## 对照源码

[OnClassCondition](https://github.com/spring-projects/spring-boot/blob/v3.4.5/spring-boot-project/spring-boot-autoconfigure/src/main/java/org/springframework/boot/autoconfigure/condition/OnClassCondition.java) · [OnPropertyCondition](https://github.com/spring-projects/spring-boot/blob/v3.4.5/spring-boot-project/spring-boot-autoconfigure/src/main/java/org/springframework/boot/autoconfigure/condition/OnPropertyCondition.java) · [OnBeanCondition](https://github.com/spring-projects/spring-boot/blob/v3.4.5/spring-boot-project/spring-boot-autoconfigure/src/main/java/org/springframework/boot/autoconfigure/condition/OnBeanCondition.java) · [ConditionEvaluationReport](https://github.com/spring-projects/spring-boot/blob/v3.4.5/spring-boot-project/spring-boot-autoconfigure/src/main/java/org/springframework/boot/autoconfigure/condition/ConditionEvaluationReport.java) · [Binder](https://github.com/spring-projects/spring-boot/blob/v3.4.5/spring-boot-project/spring-boot/src/main/java/org/springframework/boot/context/properties/bind/Binder.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
