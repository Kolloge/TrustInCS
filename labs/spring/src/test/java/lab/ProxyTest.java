package lab;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.framework.autoproxy.DefaultAdvisorAutoProxyCreator;
import org.springframework.aop.support.*;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.BeanCurrentlyInCreationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import static org.junit.jupiter.api.Assertions.*;

class ProxyTest {
    static class Catalog {
        @Autowired Pricing pricing;
        public String price() { return "42"; }
        public Pricing pricing() { return pricing; }
    }
    static class Pricing { @Autowired Catalog catalog; }
    record Left(Right right) {}
    record Right(Left left) {}

    private static void expectCycle(boolean allow, Class<?>... beans) {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.setAllowCircularReferences(allow);
            ctx.register(beans);
            var failure = assertThrows(BeanCreationException.class, ctx::refresh);
            assertTrue(failure.contains(BeanCurrentlyInCreationException.class));
        }
    }

    @Test void cycles() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.setAllowCircularReferences(true);
            ctx.register(Catalog.class, Pricing.class);
            ctx.refresh();
            var bean = ctx.getBean(Catalog.class);
            assertSame(bean, bean.pricing().catalog);
        }
        expectCycle(false, Catalog.class, Pricing.class);
        expectCycle(true, Left.class, Right.class);
    }

    @Test void earlyProxyIdentity() {
        var calls = new AtomicInteger();
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.setAllowCircularReferences(true);
            ctx.registerBean(DefaultAdvisorAutoProxyCreator.class);
            ctx.registerBean("priceAdvisor", NameMatchMethodPointcutAdvisor.class, () -> {
                var advisor = new NameMatchMethodPointcutAdvisor((MethodInterceptor) invocation -> {
                    calls.incrementAndGet();
                    return invocation.proceed();
                });
                advisor.setMappedName("price");
                return advisor;
            });
            ctx.registerBean("catalog", Catalog.class);
            ctx.registerBean("pricing", Pricing.class, bd -> bd.setLazyInit(true));
            ctx.refresh();
            var exposed = ctx.getBean(Catalog.class);
            var injected = ctx.getBean(Pricing.class).catalog;
            assertTrue(AopUtils.isCglibProxy(exposed));
            assertSame(exposed, injected);
            assertEquals("42", injected.price());
            assertEquals(1, calls.get());
        }
    }

    interface Service { String submit(); String write(); }
    static class Orders implements Service {
        public String submit() { return this.write(); }
        public String write() { return "saved"; }
    }

    @Test void proxyBoundaries() {
        for (boolean classMode : List.of(false, true)) {
            var methods = new ArrayList<String>();
            var factory = new ProxyFactory(new Orders());
            factory.setProxyTargetClass(classMode);
            factory.addAdvice((MethodInterceptor) call -> {
                methods.add(call.getMethod().getName());
                return call.proceed();
            });
            var proxy = (Service) factory.getProxy();
            assertEquals(classMode, AopUtils.isCglibProxy(proxy));
            assertEquals(!classMode, AopUtils.isJdkDynamicProxy(proxy));
            assertEquals("saved", proxy.submit());
            assertEquals(List.of("submit"), methods);
            proxy.write();
            assertEquals(List.of("submit","write"), methods);
        }
    }

    static class LocalOrders {
        public String normal() { return "normal"; }
        public final String fixed() { return "fixed"; }
    }

    @Test void finalMethod() {
        var trace = new ArrayList<String>();
        var factory = new ProxyFactory(new LocalOrders());
        factory.setProxyTargetClass(true);
        factory.addAdvice((MethodInterceptor) call -> {
            trace.add(call.getMethod().getName());
            return call.proceed();
        });
        var proxy = (LocalOrders) factory.getProxy();
        assertEquals("normal", proxy.normal());
        assertEquals("fixed", proxy.fixed());
        assertEquals(List.of("normal"), trace);
    }

    @Test void interceptorChain() {
        var trace = new ArrayList<String>();
        var factory = new ProxyFactory(new Orders());
        factory.addAdvice((MethodInterceptor) invocation -> {
            trace.add("start");
            try { return invocation.proceed(); }
            finally { trace.add("end"); }
        });
        factory.addAdvice((MethodInterceptor) invocation -> {
            if (invocation.getMethod().getName().equals("write")) {
                trace.add("denied");
                throw new IllegalArgumentException("denied");
            }
            trace.add("pass");
            return invocation.proceed();
        });
        var proxy = (Service) factory.getProxy();
        assertThrows(IllegalArgumentException.class, proxy::write);
        assertEquals(List.of("start","denied","end"), trace);
        trace.clear();
        assertEquals("saved", proxy.submit());
        assertEquals(List.of("start","pass","end"), trace);
    }
}
