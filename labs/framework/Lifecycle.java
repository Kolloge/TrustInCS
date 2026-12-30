import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Scope;
import java.util.*;

public class Lifecycle {
    static final List<String> trace = new ArrayList<>();

    @Scope("prototype")
    static class Ticket {}

    static class Checkout implements InitializingBean {
        @Autowired Ticket fixed;
        @Autowired ObjectProvider<Ticket> fresh;
        Checkout() {
            if (fixed != null) throw new AssertionError();
            trace.add("construct");
        }
        @PostConstruct void ready() {
            if (fixed == null || fresh == null) throw new AssertionError();
            trace.add("injected");
        }
        public void afterPropertiesSet() { trace.add("initialized"); }
    }

    public static void main(String[] args) {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.getBeanFactory().addBeanPostProcessor(new BeanPostProcessor() {
                public Object postProcessAfterInitialization(Object bean, String name) {
                    if (bean instanceof Checkout) trace.add("after");
                    return bean;
                }
            });
            ctx.register(Ticket.class, Checkout.class);
            ctx.refresh();
            var a = ctx.getBean(Checkout.class);
            var b = ctx.getBean(Checkout.class);
            if (a != b || a.fixed != b.fixed || a.fresh.getObject() == b.fresh.getObject())
                throw new AssertionError("scope");
            if (!trace.equals(List.of("construct", "injected", "initialized", "after")))
                throw new AssertionError(trace);
            System.out.println(trace + " fixed=same provider=different");
        }
    }
}
