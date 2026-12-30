# SpringCloud-Gateway基础原理及应用

## 路由断言与路径改写在哪一步分开？

在 Spring Cloud Gateway WebFlux 的 RoutePredicateHandlerMapping.lookupRoute 中观察候选路由与命中顺序，再到 FilteringWebHandler 查看全局过滤器和路由过滤器合并后的顺序。匹配完成后才进入选中路由的过滤链。下游收到的路径与断言使用的原始路径可能不同。

### 用三类输入做回归

| 请求 | 应核对的边界 |
| --- | --- |
| /orders/42 | 目标 routeId、改写后的路径、下游状态 |
| /ordersX/42 | 相似前缀不能误入订单服务 |
| /orders/ | 路径匹配器允许的形式与业务 ID 要求是否一致 |

实验中的显式前缀检查还要求非空后缀。真实 Path 模式与这个 Python 条件有差异，尤其要测试尾斜杠和编码字符。若没有命中路由，记录没有任何出站调用；若已经转发却返回 404，核对下游路径。

在仓库根目录运行 [实验源码](../../../../labs/routing.py)。环境依赖见 [实验指南](../../../../labs/README.md)。

```sh
python3 labs/routing.py
```

继续阅读 [SpringCloud-OpenFeign基础原理及应用](springcloud-openfeign.md)。

本文自定义断言基于 WebFlux。先判断请求能否命中路由，再由过滤器修改请求或响应。例如测试 /orders/42 和 /ordersX/42 是否分别命中 /orders/**。记录最终 routeId 和下游收到的路径，避免把 RewritePath 的错误归为断言失败。事件循环上应避免阻塞 I/O。

Gateway 根据请求条件选择目标路由，并在转发链上执行过滤器。

### 自定义断言

假设我不想使用gateway自带的一些断言，想要自己实现断言，那么可以按照以下方式进行自定义

```java
//方法的名称命名十分重要，一定要保持着自定义断言名称 + RoutePredicateFactory结尾方式
//如我以UID进行判断，那么我就可以起如下名称，同样的这里类名怎么起，对应的在配置文件中配置断言的时候就写对应的自定义名称，原因放在yml配置后面说明
@Component
public class UidRoutePredicateFactory extends AbstractRoutePredicateFactory<UidRoutePredicateFactory.UidConfig> {


    public UidRoutePredicateFactory(){
        super(UidRoutePredicateFactory.UidConfig.class);
    }

    @Override
    public List<String> shortcutFieldOrder() {
        //按照yml中自己配置的顺序进行读取，放置到config中
        return Collections.singletonList("minId");
    }

    @Override
    public Predicate<ServerWebExchange> apply(UidRoutePredicateFactory.UidConfig config) {
        return serverWebExchange -> {
            //从请求里拿取出来我们要判断的参数
            String uidStr = serverWebExchange.getRequest().getQueryParams().getFirst("uid");
            if (StringUtils.isNotBlank(uidStr)){
                //进行uid判断
                return Integer.parseInt(uidStr) > config.getMinId();
            }
            return true;
        };
    }

    @Data
    static class UidConfig {
        //接受配置的参数信息
        private int minId;
    }
}
```

对应我在yml文件中的配置

```yaml
server:
  port: 8090

spring:
  application:
    name: api-gateway
  cloud:
    gateway:
      routes:
        - id: consumer-feign
          order: 1
          uri: lb://service-consumer-feign
          predicates:
            - Path=/feignGateway/**
            - Uid=1252 #这里就一定要注意，需要是自己自定义断言类时自己定义的名称
          filters:
            - StripPrefix=1
eureka:
  client:
    register-with-eureka: true
    fetch-registry: true
    service-url:
      defaultZone: http://eureka01.eomon.com:7001/eureka

```

yml中断言名称是怎么和我自定义的断言类关联上的？

```java
public class RouteDefinitionRouteLocator implements RouteLocator, BeanFactoryAware, ApplicationEventPublisherAware {

    /**
     * Default filters name.
     */
    public static final String DEFAULT_FILTERS = "defaultFilters";

    protected final Log logger = LogFactory.getLog(getClass());

    private final RouteDefinitionLocator routeDefinitionLocator;

    private final ConfigurationService configurationService;

    //核心的便是这个map，维护的是断言及断言名的关系，后续也是通过名称来进行查找使用
    private final Map<String, RoutePredicateFactory> predicates = new LinkedHashMap<>();

    private final Map<String, GatewayFilterFactory> gatewayFilterFactories = new HashMap<>();

    private final GatewayProperties gatewayProperties;


    public RouteDefinitionRouteLocator(RouteDefinitionLocator routeDefinitionLocator,
                                       List<RoutePredicateFactory> predicates,
                                       List<GatewayFilterFactory> gatewayFilterFactories,
                                       GatewayProperties gatewayProperties,
                                       ConfigurationService configurationService) {
        this.routeDefinitionLocator = routeDefinitionLocator;
        this.configurationService = configurationService;
        //对应的初始化方法
        initFactories(predicates);
        gatewayFilterFactories.forEach(
                factory -> this.gatewayFilterFactories.put(factory.name(), factory));
        this.gatewayProperties = gatewayProperties;
    }

    //初始化断言factory的方法
    private void initFactories(List<RoutePredicateFactory> predicates) {
        predicates.forEach(factory -> {
            //factory获取name，这个是RoutePredicateFactory接口默认实现的
            String key = factory.name();
            if (this.predicates.containsKey(key)) {
                this.logger.warn("A RoutePredicateFactory named " + key
                        + " already exists, class: " + this.predicates.get(key)
                        + ". It will be overwritten.");
            }
            this.predicates.put(key, factory);
            if (logger.isInfoEnabled()) {
                logger.info("Loaded RoutePredicateFactory [" + key + "]");
            }
        });
    }

    //这个其实是RoutePredicateFactory接口的方法
    default String name() {
        return NameUtils.normalizeRoutePredicateName(getClass());
    }

    //这个就是NameUtils里对应的方法
    public static String normalizeRoutePredicateName(
            Class<? extends RoutePredicateFactory> clazz) {
        //这个getSimpleName是Class的方法，其实就是全路径名称根据.来截取的类名，也就是类名。
        //那么很明显，我们自己定义的断言类的名称是：UidRoutePredicateFactory
        //RoutePredicateFactory.class.getSimpleName()的名称是：RoutePredicateFactory
        //直接replace掉不就是剩下了个Uid了
        //所以放入map时的key就是Uid，yml配置的名称就会传入去map根据名称找到对应的断言处理
        return removeGarbage(clazz.getSimpleName()
                .replace(RoutePredicateFactory.class.getSimpleName(), ""));
    }
}
```

---

[返回 TrustInCS 目录](../../../../README.md)
