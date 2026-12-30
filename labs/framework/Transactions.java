import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.SimpleTransactionStatus;

@Configuration(proxyBeanMethods = false)
@EnableTransactionManagement
public class Transactions {
    static final List<String> events = new ArrayList<>();

    @Bean PlatformTransactionManager txManager() {
        return new PlatformTransactionManager() {
            public TransactionStatus getTransaction(TransactionDefinition def) {
                events.add("begin");
                return new SimpleTransactionStatus();
            }
            public void commit(TransactionStatus status) { events.add("commit"); }
            public void rollback(TransactionStatus status) { events.add("rollback"); }
        };
    }

    @Bean Checkout checkout() { return new Checkout(); }

    public static class Checkout {
        public void submit() { this.write(false); }
        @Transactional public void write(boolean fail) {
            events.add("write");
            if (fail) throw new IllegalStateException("business failure");
        }
    }

    static void verify(String... expected) {
        System.out.println(events);
        if (!events.equals(List.of(expected))) throw new AssertionError(events);
        events.clear();
    }

    public static void main(String[] args) {
        try (var ctx = new AnnotationConfigApplicationContext(Transactions.class)) {
            var bean = ctx.getBean(Checkout.class);
            bean.write(false);
            verify("begin", "write", "commit");
            bean.submit();
            verify("write");
            try {
                bean.write(true);
                throw new AssertionError("expected business failure");
            } catch (IllegalStateException expected) {
                verify("begin", "write", "rollback");
            }
        }
    }
}
