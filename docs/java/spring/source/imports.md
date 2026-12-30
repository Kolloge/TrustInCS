# Boot 自动配置：从 imports 文件追到 BeanDefinition

项目有一个运费组件。业务应用没有调用 registerBean，也没有直接 Import 组件类，只打开 EnableAutoConfiguration。容器怎样找到 ShippingAutoConfiguration？这里要验证的是候选发现，而不仅是把一个配置类手工传进测试后，里面的 Bean 能否创建。

![Boot 自动配置：从 imports 文件追到 BeanDefinition](../../../figures/spring-imports.svg)

## 第一步：确认类路径上有资源

实验在 [AutoConfiguration.imports](../../../../labs/spring/src/test/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports) 中登记一行完整类名。

```text
lab.ShippingAutoConfiguration
```

这份清单位于测试资源目录，只在该测试工程中示范自动配置发现。发布自己的 starter 时，生产自动配置模块应把对应文件放在 src/main/resources，并检查最终制品是否保留了该路径。一个 JAR 被正确依赖不保证重新打包后资源一定还在。

## 第二步：区分发现、过滤与注册

EnableAutoConfiguration 引入 AutoConfigurationImportSelector。它使用延迟导入机制，让常规配置解析可以先进行。ConfigurationClassParser 在处理延迟选择器时按组收集选择结果。阅读 getAutoConfigurationEntry、getCandidateConfigurations 和 AutoConfigurationGroup.selectImports。

ImportCandidates 按注解类名组合资源位置，从类加载器能访问的清单收集类名。之后还要经过重复项处理、显式排除、导入过滤和排序。不是所有条件都只在这个阶段判断。某些条件需要等到 Bean 定义注册阶段才能依据已有候选作决定。

排序表达配置处理的相对顺序，不能用 AutoConfigureAfter 代替实际依赖注入来保证某个实例先创建。配置类成为候选、Bean 方法注册为定义、产生单例是三个不同观察点。

## 第三步：用一个会失败的实验验证发现链

在仓库根目录运行 [实验代码](../../../../labs/spring/src/test/java/lab/BootTest.java)，需要 JDK 21 和 Maven 3.9。

```sh
mvn -f labs/spring/pom.xml -Dtest=BootTest#discoversImports test
```

BootTest.discoversImports 只把 Entry 作为用户配置交给 ApplicationContextRunner。Entry 开启自动配置，没有扫描 lab 包。断言最终拿到 Quote("east",12)，再从 ConditionEvaluationReport 检查目标配置是否完整匹配。

与之对照，[条件矩阵](conditions.md) 显式注册 AutoConfigurations.of。临时从清单移除那一行，执行 clean test 以清理旧测试资源。预期发现测试失败，而直接注册的矩阵仍能运行。若两个测试都成功，检查是否残留其他清单或组件扫描意外引入了配置类。复测后恢复该行。

历史项目中的 spring.factories 仍可承担其他工厂扩展职责。分析 Boot 3.4 的自动配置清单时，以本例的 imports 路径和实际依赖版本为准。

## 对照源码

[EnableAutoConfiguration](https://github.com/spring-projects/spring-boot/blob/v3.4.5/spring-boot-project/spring-boot-autoconfigure/src/main/java/org/springframework/boot/autoconfigure/EnableAutoConfiguration.java) · [AutoConfigurationImportSelector](https://github.com/spring-projects/spring-boot/blob/v3.4.5/spring-boot-project/spring-boot-autoconfigure/src/main/java/org/springframework/boot/autoconfigure/AutoConfigurationImportSelector.java) · [AutoConfigurationSorter](https://github.com/spring-projects/spring-boot/blob/v3.4.5/spring-boot-project/spring-boot-autoconfigure/src/main/java/org/springframework/boot/autoconfigure/AutoConfigurationSorter.java) · [ImportCandidates](https://github.com/spring-projects/spring-boot/blob/v3.4.5/spring-boot-project/spring-boot/src/main/java/org/springframework/boot/context/annotation/ImportCandidates.java) · [ConfigurationClassParser](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-context/src/main/java/org/springframework/context/annotation/ConfigurationClassParser.java)

---

[Spring 源码专题](map.md) · [实验指南](../../../../labs/spring/README.md) · [返回 TrustInCS 目录](../../../../README.md)
