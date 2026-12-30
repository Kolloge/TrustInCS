package lab;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import javax.sql.DataSource;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.*;
import static org.junit.jupiter.api.Assertions.*;

class TransactionTest {
    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    static class Config {
        @Bean DataSource dataSource() {
            return new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        }
        @Bean DataSourceTransactionManager txManager(DataSource ds) {
            return new DataSourceTransactionManager(ds);
        }
        @Bean JdbcTemplate sql(DataSource ds) { return new JdbcTemplate(ds); }
        @Bean Audit audit(JdbcTemplate sql) { return new Audit(sql); }
        @Bean Checkout checkout(JdbcTemplate sql, Audit audit) { return new Checkout(sql, audit); }
    }

    static class Audit {
        final JdbcTemplate sql;
        Audit(JdbcTemplate sql) { this.sql = sql; }
        private boolean active() { return TransactionSynchronizationManager.isActualTransactionActive(); }
        @Transactional(propagation = Propagation.SUPPORTS)
        public boolean supports() { return active(); }
        @Transactional(propagation = Propagation.NOT_SUPPORTED)
        public boolean suspended() { return active(); }
        @Transactional(propagation = Propagation.MANDATORY)
        public boolean mandatory() { return active(); }
        @Transactional(propagation = Propagation.NEVER)
        public boolean never() { return active(); }

        @Transactional public void required() {
            sql.update("insert into journal values ('audit')");
            throw new IllegalArgumentException("audit failed");
        }
        @Transactional(propagation = Propagation.REQUIRES_NEW)
        public int independent() {
            sql.update("insert into journal values ('audit')");
            return sql.queryForObject("select session_id()", Integer.class);
        }
        @Transactional(propagation = Propagation.NESTED)
        public void nested() {
            sql.update("insert into journal values ('audit')");
            throw new IllegalArgumentException("audit failed");
        }
    }

    static class Checkout {
        final JdbcTemplate sql;
        final Audit audit;
        Checkout(JdbcTemplate sql, Audit audit) { this.sql = sql; this.audit = audit; }
        void record(String label) { sql.update("insert into journal values (?)", label); }

        @Transactional public void inspect(List<String> events) throws Exception {
            assertTrue(TransactionSynchronizationManager.hasResource(sql.getDataSource()));
            record("order");
            long id = sql.queryForObject("select session_id()", Long.class);
            assertEquals(id, sql.queryForObject("select session_id()", Long.class));
            try (var pool = Executors.newSingleThreadExecutor()) {
                assertFalse(pool.submit(() -> TransactionSynchronizationManager
                    .isActualTransactionActive()).get(5, TimeUnit.SECONDS));
            }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                public void beforeCommit(boolean readOnly) { events.add("before"); }
                public void afterCommit() { events.add("after"); }
                public void afterCompletion(int status) { events.add("status=" + status); }
            });
            events.add("method");
        }

        @Transactional public void catchInner(boolean savepoint) {
            record("order");
            try {
                if (savepoint) audit.nested();
                else audit.required();
            } catch (IllegalArgumentException failure) {
                record("handled");
            }
        }

        @Transactional public void outerAfterNested() {
            catchInner(true);
            throw new IllegalStateException("outer failed");
        }

        @Transactional public void outerFailure() {
            int outer = sql.queryForObject("select session_id()", Integer.class);
            record("order");
            int inner = audit.independent();
            assertNotEquals(outer, inner);
            assertEquals(outer, sql.queryForObject("select session_id()", Integer.class));
            throw new IllegalStateException("checkout failed");
        }

        @Transactional public void checked() throws IOException {
            record("checked");
            throw new IOException();
        }
        @Transactional(rollbackFor = IOException.class)
        public void strict() throws IOException {
            record("strict");
            throw new IOException();
        }
        @Transactional public void writeAndFail() {
            record("write");
            throw new IllegalStateException();
        }
        public void self() { this.writeAndFail(); }
        @Transactional public void swallowed() {
            try { this.writeAndFail(); }
            catch (IllegalStateException ignored) { record("handled"); }
        }
    }

    AnnotationConfigApplicationContext ctx;
    Checkout checkout;
    JdbcTemplate sql;
    @BeforeEach void open() {
        ctx = new AnnotationConfigApplicationContext(Config.class);
        checkout = ctx.getBean(Checkout.class);
        sql = ctx.getBean(JdbcTemplate.class);
        sql.execute("create table journal(label varchar(32) primary key)");
    }
    @AfterEach void close() {
        try { sql.execute("shutdown"); }
        finally { ctx.close(); }
    }
    List<String> rows() {
        assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
        return sql.queryForList("select label from journal order by label", String.class);
    }
    @Test void connectionAndCallbacks() throws Exception {
        var events = new ArrayList<String>();
        checkout.inspect(events);
        events.add("caller");
        assertEquals(List.of("method","before","after","status=0","caller"), events);
        assertEquals(List.of("order"), rows());
    }
    @Test void participationRules() {
        var audit = ctx.getBean(Audit.class);
        var conflict = org.springframework.transaction.IllegalTransactionStateException.class;
        assertFalse(audit.supports());
        assertFalse(audit.never());
        assertFalse(audit.suspended());
        assertThrows(conflict, audit::mandatory);
        new TransactionTemplate(ctx.getBean(DataSourceTransactionManager.class)).executeWithoutResult(status -> {
            assertTrue(audit.supports());
            assertFalse(audit.suspended());
            assertTrue(audit.mandatory());
            assertThrows(conflict, audit::never);
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
        });
    }
    @Test void requiredRollbackOnly() {
        assertThrows(UnexpectedRollbackException.class, () -> checkout.catchInner(false));
        assertTrue(rows().isEmpty());
    }
    @Test void nestedSavepoint() {
        checkout.catchInner(true);
        assertEquals(List.of("handled","order"), rows());
    }
    @Test void outerRollbackWins() {
        assertThrows(IllegalStateException.class, checkout::outerAfterNested);
        assertTrue(rows().isEmpty());
    }
    @Test void requiresNewCommits() {
        assertThrows(IllegalStateException.class, checkout::outerFailure);
        assertEquals(List.of("audit"), rows());
    }
    @Test void exceptionRules() {
        assertThrows(IOException.class, checkout::checked);
        assertThrows(IOException.class, checkout::strict);
        assertEquals(List.of("checked"), rows());
    }
    @Test void proxyBypass() {
        assertThrows(IllegalStateException.class, checkout::writeAndFail);
        assertTrue(rows().isEmpty());
        assertThrows(IllegalStateException.class, checkout::self);
        assertEquals(List.of("write"), rows());
        sql.update("delete from journal");
        checkout.swallowed();
        assertEquals(List.of("handled","write"), rows());
    }
}
