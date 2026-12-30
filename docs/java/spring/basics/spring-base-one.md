# Spring 基础知识点

[Spring 源码专题](../source/map.md) · [依赖注入的候选消歧](../source/inject.md)

## 从 getBean 追到一个可用的结算对象

![从 getBean 追到一个可用的结算对象](../../../figures/spring-bean.svg)

假设 Checkout 是单例，Ticket 是每次查找都新建的 prototype。为什么连续两次调用 checkout.fixed 会拿到同一张票？先在 [Lifecycle.java](../../../../labs/framework/Lifecycle.java) 的构造器和 ready 方法各打一个断点。

### 读 Spring Framework 6.2.6 的三处源码

1. [AbstractBeanFactory.doGetBean](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/AbstractBeanFactory.java) 将名字转换为规范名称，检查共享实例。例子中普通非懒加载单例在 refresh 期间就会被创建，用户第一次调用 getBean 可能只看到缓存命中。
2. [AbstractAutowireCapableBeanFactory.doCreateBean](https://github.com/spring-projects/spring-framework/blob/v6.2.6/spring-beans/src/main/java/org/springframework/beans/factory/support/AbstractAutowireCapableBeanFactory.java) 中，实例化、属性填充和初始化是不同阶段。构造器返回时字段尚未注入，populateBean 通过后处理器处理字段。构造器注入则在调用构造器前解析参数。
3. initializeBean 可以返回另一个对象。记录初始化方法中的 this 与容器最终返回对象的类型，判断代理在哪一步出现。该实验没有配置自动代理，所以对象标识保持不变。

### 把作用域和持有时间分开验证

两次取得的 Checkout 相同。fixed 在填充单例时只解析一次，保存的引用会和单例一起存活。fresh 字段持有 ObjectProvider，两次 getObject 分别向容器请求 Ticket，所以结果不同。去掉 Ticket 上的 Scope，最后一条不同实例的断言应失败。这个反例能区分提供器的延迟查找能力与目标的实际作用域。

在仓库根目录运行 [实验源码](../../../../labs/framework/run.sh)。环境依赖见 [实验指南](../../../../labs/README.md)。

```sh
sh labs/framework/run.sh
```

继续阅读 [Spring 注解相关知识点-PostConstruct分析](spring-annotation-postconstruct.md)。

## 从依赖图验证作用域

把 prototype Bean 直接注入 singleton 的构造器，连续调用两次业务方法，比较依赖的对象标识。构造注入只在创建这个 singleton 时解析一次。若每次调用都要新对象，注入 ObjectProvider 并在方法中调用 getObject。再核对对象的释放责任，特别是持有文件或连接的 prototype。

### Spring 基础知识汇总

#### Spring有哪些模块？

- aop
  - 面向切面编程
- aspects
  - 提供对aspect的支持
- beans
- context
- core
- expression
  - 表达式语言
- instrument
  - java装配支持
- jcl
  - 日志框架
- jdbc
  - 对jdbc的整合
- jms
  - 消息服务
- messaging
  - 消息统一实现标准
- orm
- oxm
  - XML编列
- test
  - 测试
- tx
  - 事务抽象
- web
- webflux
- webmvc
- websocket

#### 什么是Spring IoC？

- inversion of control(控制反转)，又可以称为好莱坞原则，不要给我们打电话，我们会给你打电话。
- IoC也就是由Spring来控制对象的生命周期以及关系，而非我们自己控制。

#### 依赖查找和依赖注入的区别？

- 依赖查找
  - 主动去IoC容器获取
  - 实现比较繁琐
  - 由于需要主动去获取，会侵入业务逻辑
  - 依赖于容器提供的API
  - 可读性较好
- 依赖注入
  - 由IoC容器提供数据，处于被动
  - 实现起来十分便利
  - 侵入性低
  - 不依赖于容器的API
  - 可读性较低

#### 候选数量怎样决定查找结果？

假设按接口查找，多个实现之间没有 Primary、优先级或其他唯一选择依据。

| API | 零个候选 | 一个候选 | 多个无法消歧的候选 |
| --- | --- | --- | --- |
| getBean(Class) / ObjectProvider.getObject | 缺失异常 | 返回实例 | 不唯一异常 |
| ObjectProvider.getIfAvailable | null | 返回实例 | 不唯一异常 |
| ObjectProvider.getIfUnique | null | 返回实例 | null |
| getBeansOfType | 空 Map | 单元素 Map | 多元素 Map |

getIfAvailable 只处理不存在的情况。若 Bean 构造过程抛异常，调用方仍会看到创建失败。把第二个 Ticket 实现加入实验时，先观察抛出的异常，再决定用限定名、Primary 还是集合注入。不要把配置错误变成静默回退。

#### 依赖查找时经典的异常

Spring中定义了一个经典的BeansException，其对应的子类型均为常见的Bean相关的错误异常。

- NoSuchBeanDefinitionException
  - 若是查找的Bean在IoC容器中不存在时会触发，如之前说明的BeanFactory#getBean，ObjectFactory#getObject
- NoUniqueBeanDefinitionException
  - 按照类型进行查找时，IoC中存在多个实例，常见的就是多个实现都注册到了IoC
- BeanInstantiationException
  - 当Bean所对应的类型非具体的类时，如注册一个接口进IoC时
- BeanCreationException
  - 在Bean初始化过程中，也就是进行初始化方法的时候异常，如实现InitializingBean在afterPropertiesSet重写中异常，以及@PostConstrut注解声明的初始化方法
- BeanDefinitionStoreException
  - 当BeanDefinition配置元信息非法时，如XML资源无法打开

#### 依赖注入的模式

- 手动模式 配置或编程的方式，提前安排注入规则
  - XML资源配置元信息
  - Java注解配置元信息
  - API配置元信息
- 自动模式 实现方提供依赖自动关联的方式，按照内建的注入规则
  - Autowiring自动绑定

#### 依赖注入的类型

- Setter注入
  - 通过调用set方法进行注入，可以实现再次注入
    - 手动模式实现
      - XML资源配置元信息

        - property标签，使用ref方式

          - ```xml
            <property name="info" ref="baseInfo" />

            ```
      - Java注解
        - 使用@Autowired注解标注在方法上
          - ```java
            @Component
            public class InfoDemo {

                private Info info;

                @Autowired
                public void setInfo(Info info){
                    this.info = info;
                }
            }
            ```
        - 同样的@Resource和@Inject注解也可以
      - API配置元信息
        - 使用BeanDefinitionBudilder.genericBeanDefinition(class)来生成指定类的builder，然后采用builder的addPropertyReference方法来将对应的依赖引用到我们指定类中。最后将对应的beanDefinition注册到容器中。
    - 自动模式实现（在XML方法上使用的比较多）
      - byName
        - 使用autowire标签指定byName就会根据名称自动依赖注入
      - byType
        - 使用autowire标签指定byType就会根据名称自动依赖注入
- 构造器注入
  - 通过构造器参数进行注入
    - 手动模式实现
      - XML资源配置元信息
        - 使用ref标签
          - ```xml
            <constructor name="info" ref="baseInfo" />
            ```
      - Java注解
        - 使用@Autowired注解标注构造器方法上
          - ```java
            @Component
            public class InfoDemo {

                private Info info;

               @Autowired
               public InfoDemo(Info info){
                   this.info = info;
               }
            }
            ```
      - API配置元信息
        - 使用BeanDefinitionBudilder.genericBeanDefinition(class)来生成指定类的builder，然后采用builder的addConstructorArgReference方法。最后将对应的beanDefinition注册到容器中。
    - 自动模式实现（在XML方法上使用的比较多）
      - constructor
        - 使用autowire标签指定constructor
- 字段
  - 比如在成员变量上直接使用Autowired注解进行注入，不被推荐
- 接口回调
  - 如内建Aware接口，自己创建的bean通过实现诸多aware接口并重写对应的方法实现内建的bean的注入到当前的bean中
    - BeanFactoryAware: 获取IoC容器-BeanFactory
    - ApplicationContextAware: 获取Spring应用上下文-ApplicationContext对象
    - EnvironmentAware: 获取Environment对象
    - ResourceLoaderAware: 获取资源加载器对象-ResourceLoader
    - BeanClassLoaderAware: 获取加载当前Bean Class的ClassLoader
    - BeanNameWare: 获取当前bean的名称
    - MessageSourceAware: 获取MessageSource对象，用于Spring国际化
    - ApplicationEventPublisherAware: 获取ApplicationEventPublisher对象，用于Spring事件
    - EmbeddedValueResolverAware: 获取StringValueResolver对象，用于占位符处理


#### 如何选择依赖注入类型

* 依赖不多的情况下，使用构造器方式注入，注入顺序固定，虽然推荐，但是依赖太多会使得构造器方法过于臃肿
* 依赖较多的情况下，使用Setter方法注入，当然Setter方法注入也有缺点，就是注入顺序完全依赖用户操作，前后依赖时可能会有问题
* 想要操作便利便利省事，字段注入，很多业务上都是这么写，虽然不推荐，但是写起来确实十分便捷


#### 基础类型的注入（非bean）
- 原生类型: boolean、byte、char、short、int、float、long、double
- 标量类型: Number、Character、Boolean、Enum、Locale、Charset、Currency、Properties、UUID
- 常规类型: Object、String、TimeZone、Calendar、Optional等
- Spring类型: Resource、InputSource、Formatter等


#### Qualifier注解作用
- 当存在相同类型但是名称不同的Bean时，直接进行按照类型注入会抛出异常，此时可以使用@Qualifier注解配合进行依赖注入
```java
@Component
public class InfoDemo {

    @Autowired
    @Qualifier("info1")
    private Info info;
    
}
```
- 分组进行限定
```java
@Component
public class InfoDemo {

    //实现将标记了Qualifier作为一个组合进行注入
    @Autowired
    @Qualifier
    private Collection<Info> infos;
    
    
    @Bean
    @Qualifier
    public Info info2(){
        Info info2 = new Info();
        info2.setInfo("2");
        return info2;
    }

    @Bean
    @Qualifier
    public Info info3(){
        Info info3 = new Info();
        info3.setInfo("3");
        return info3;
  }
}
```


- 分组进行限定扩展版
  - 可以通过扩展@Qualifier注解来实现自己的注解，其用法和@Qualifier一样，将自定义的注解标记在@Bean的方法上，在@Autowired注入Bean的时候添加自定义的注解实现注入
  - @LoadBalanced就是对应的实现

#### bean的生命周期

- bean的核心周期为：实例化->依赖注入->初始化->使用->销毁
  - 实例化的方式有哪些：
    - 使用构造器进行实例化
    - 使用静态工厂方法进行实例化
    - 使用Bean工厂方法
    - 使用FactoryBean
    - 通过serviceLoaderFactoryBean的方式：此种方式使用的是java的spi机制，通过使用serviceloader进行实现类的加载。
  - 初始化的方式有哪些：
    - @PostConstruct，容器刷新过程中会在最后初始化非lazy bean的时候进行回调对应bean中被该注解标记的方法。
    - 实现了InitializingBean接口，需要重写afterPropertiesSet，同样的容器刷新时最后进行初始化的时候会调用afterPropertiesSet方法，执行方法中自定义的初始化方式。
    - @Bean注解的时候指定对应的初始化方法
  - 销毁的方式有哪些：
    - 使用@preDestroy注解
    - 实现DisposableBean接口的destroy方法
    - 同样的是使用@Bean的时候指定对应的destroy的方法

#### Spring 后置处理器是做什么的？

- 在Spring中后置处理器分为：BeanFactory后置处理器和Bean后置处理器。其实后置处理器这种机制主要是为了在实例化对象之后进行一系列的操作。
- BeanFactory后置处理器：实例化BeanFactory之后进行的扫描操作由后置处理器进行。
- Bean后置处理器：实例化一个bean之后，使用后置处理器对对象进行加工，如以来注入，aop等操作。

---

[返回 TrustInCS 目录](../../../../README.md)
