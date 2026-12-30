package lab;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.*;
import static org.junit.jupiter.api.Assertions.*;

class ContainerTest {
    record Channel(String name) {}

    @Test void definitionsBeforeInstances() {
        var trace = new ArrayList<String>();
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("shipping", Channel.class, () -> {
                trace.add("create");
                return new Channel("ground");
            });
            ctx.addBeanFactoryPostProcessor(factory -> {
                assertTrue(factory.containsBeanDefinition("shipping"));
                assertFalse(factory.containsSingleton("shipping"));
                trace.add("definition");
            });
            assertTrue(trace.isEmpty());
            ctx.refresh();
            assertEquals(List.of("definition", "create"), trace);
            assertSame(ctx.getBean(Channel.class), ctx.getBean("shipping"));
        }
    }

    record Router(Channel preferred, @Qualifier("sea") Channel fallback,
                  Map<String, Channel> channels) {}

    @Test void resolveCandidates() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("air", Channel.class, () -> new Channel("air"), bd -> bd.setPrimary(true));
            ctx.registerBean("sea", Channel.class, () -> new Channel("sea"));
            ctx.register(Router.class);
            ctx.refresh();
            var router = ctx.getBean(Router.class);
            assertEquals("air", router.preferred().name());
            assertEquals("sea", router.fallback().name());
            assertEquals(Set.of("sea","air"), router.channels().keySet());
        }
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("a", Channel.class, () -> new Channel("a"));
            ctx.registerBean("b", Channel.class, () -> new Channel("b"));
            ctx.refresh();
            var provider = ctx.getBeanProvider(Channel.class);
            assertNull(provider.getIfUnique());
            assertThrows(NoUniqueBeanDefinitionException.class, provider::getIfAvailable);
        }
    }

    static class Managed implements InitializingBean, DisposableBean {
        final List<String> trace;
        @Autowired Channel channel;
        Managed(List<String> trace) {
            this.trace = trace;
            assertNull(channel);
            trace.add("construct");
        }
        @PostConstruct void setup() { assertNotNull(channel); trace.add("injected"); }
        public void afterPropertiesSet() { trace.add("afterPropertiesSet"); }
        void start() { trace.add("start"); }
        @PreDestroy void stop() { trace.add("preDestroy"); }
        public void destroy() { trace.add("destroy"); }
        void shutdown() { trace.add("shutdown"); }
    }

    @Test void initAndDestroy() {
        var trace = new ArrayList<String>();
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(Channel.class, () -> new Channel("air"));
            ctx.registerBean("managed", Managed.class, () -> new Managed(trace), bd -> {
                bd.setInitMethodName("start");
                bd.setDestroyMethodName("shutdown");
            });
            ctx.getBeanFactory().addBeanPostProcessor(new BeanPostProcessor() {
                public Object postProcessAfterInitialization(Object bean, String name) {
                    if (name.equals("managed")) trace.add("after");
                    return bean;
                }
            });
            ctx.refresh();
            assertEquals(List.of("construct","injected","afterPropertiesSet","start","after"), trace);
        }
        assertEquals(List.of("preDestroy","destroy","shutdown"), trace.subList(5, trace.size()));
    }

    @Configuration
    static class Full {
        @Bean Channel channel() { return new Channel("a"); }
        @Bean Holder holder() { return new Holder(channel()); }
    }
    @Configuration(proxyBeanMethods = false)
    static class Lite {
        @Bean Channel channel() { return new Channel("a"); }
        @Bean Holder holder() { return new Holder(channel()); }
    }
    record Holder(Channel channel) {}
    @Test void configurationModes() {
        try (var full = new AnnotationConfigApplicationContext(Full.class);
             var lite = new AnnotationConfigApplicationContext(Lite.class)) {
            assertSame(full.getBean(Channel.class), full.getBean(Holder.class).channel());
            assertNotSame(lite.getBean(Channel.class), lite.getBean(Holder.class).channel());
        }
    }

    static class Factory implements FactoryBean<Channel> {
        int calls;
        public Channel getObject() { return new Channel("v" + ++calls); }
        public Class<?> getObjectType() { return Channel.class; }
    }

    @Test void factoryAndProduct() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("shipping", Factory.class);
            ctx.refresh();
            var factory = ctx.getBean("&shipping", Factory.class);
            assertEquals(0, factory.calls);
            var product = ctx.getBean("shipping", Channel.class);
            assertSame(product, ctx.getBean("shipping"));
            assertSame(factory, ctx.getBeanFactory().getSingleton("shipping"));
            assertEquals(1, factory.calls);
        }
    }
}
