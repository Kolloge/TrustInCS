package lab;

import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OrderFlowTest {
    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
    @EnableWebMvc
    static class App {
        @Bean DataSource dataSource() {
            return new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        }
        @Bean DataSourceTransactionManager transactions(DataSource ds) {
            return new DataSourceTransactionManager(ds);
        }
        @Bean JdbcTemplate sql(DataSource ds) { return new JdbcTemplate(ds); }
        @Bean Sales sales(JdbcTemplate sql) { return new Sales(sql); }
        @Bean Endpoint endpoint(Sales sales) { return new Endpoint(sales); }
    }
    @ResponseStatus(HttpStatus.CONFLICT)
    static class SoldOut extends RuntimeException {}

    static class Sales {
        final JdbcTemplate sql;
        Sales(JdbcTemplate sql) { this.sql = sql; }
        @Transactional public void buy(long id) {
            sql.update("insert into orders(id) values (?)", id);
            if (sql.update("update stock set n=n-1 where sku=7 and n>0") != 1)
                throw new SoldOut();
        }
    }
    @RestController
    static class Endpoint {
        final Sales sales;
        Endpoint(Sales sales) { this.sales = sales; }
        @PostMapping("/buy/{id}") @ResponseStatus(HttpStatus.CREATED)
        void buy(@PathVariable("id") long id) { sales.buy(id); }
    }

    @Test void httpToCommit() throws Exception {
        try (var ctx = new AnnotationConfigWebApplicationContext()) {
            ctx.setServletContext(new MockServletContext());
            ctx.register(App.class);
            ctx.refresh();
            var sql = ctx.getBean(JdbcTemplate.class);
            try {
                sql.execute("create table orders(id bigint primary key)");
                sql.execute("create table stock(sku int primary key, n int not null check(n>=0))");
                sql.update("insert into stock values(7,1)");
                assertTrue(AopUtils.isAopProxy(ctx.getBean(Endpoint.class).sales));
                var mvc = MockMvcBuilders.webAppContextSetup(ctx).build();
                mvc.perform(post("/buy/41")).andExpect(status().isCreated());
                mvc.perform(post("/buy/42")).andExpect(status().isConflict());
                assertEquals(java.util.List.of(41L), sql.queryForList("select id from orders", Long.class));
                assertEquals(0, sql.queryForObject("select n from stock where sku=7", Integer.class));
            } finally { sql.execute("shutdown"); }
        }
    }
}
