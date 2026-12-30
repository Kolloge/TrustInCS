package lab;

import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.Banner;
import org.springframework.boot.context.event.ApplicationStartedEvent;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.*;
import org.springframework.boot.autoconfigure.condition.ConditionEvaluationReport;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import lab.ShippingAutoConfiguration.Quote;
import static org.junit.jupiter.api.Assertions.*;

class BootTest {
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class Entry {}

    private final ApplicationContextRunner isolated = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(ShippingAutoConfiguration.class));
    private final ApplicationContextRunner enabled = isolated.withPropertyValues(
        "shipping.enabled=true", "shipping.region=east", "shipping.fee=12");

    @Configuration(proxyBeanMethods = false)
    static class Launch {
        final List<String> trace = new ArrayList<>();

        @Bean
        ApplicationRunner hook(Environment env) {
            return args -> {
                assertEquals("cli", env.getProperty("shipping.region"));
                assertTrue(args.containsOption("shipping.region"));
                trace.add("runner");
            };
        }
    }

    @Test void realLaunch() {
        var app = new SpringApplication(Launch.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        app.setBannerMode(Banner.Mode.OFF);
        app.setRegisterShutdownHook(false);
        app.setDefaultProperties(Map.of("shipping.region", "fallback"));

        app.addListeners(event -> {
            if (event instanceof ApplicationStartedEvent started)
                started.getApplicationContext().getBean(Launch.class).trace.add("started");
            if (event instanceof ApplicationReadyEvent ready)
                ready.getApplicationContext().getBean(Launch.class).trace.add("ready");
        });
        try (var ctx = app.run("--shipping.region=cli")) {
            assertEquals("cli", ctx.getEnvironment().getProperty("shipping.region"));
            assertEquals(List.of("started","runner","ready"), ctx.getBean(Launch.class).trace);
        }
    }

    @Test void discoversImports() {
        new ApplicationContextRunner().withUserConfiguration(Entry.class)
            .withPropertyValues("shipping.enabled=true", "shipping.region=east","shipping.fee=12")
            .run(ctx -> {
                assertNull(ctx.getStartupFailure());
                assertEquals(new Quote("east",12), ctx.getBean(Quote.class));
                assertTrue(ConditionEvaluationReport.get(ctx.getBeanFactory())
                    .getConditionAndOutcomesBySource().get(ShippingAutoConfiguration.class.getName()).isFullMatch());
            });
    }
    @Test void conditionalMatrix() {
        isolated.run(ctx -> assertTrue(ctx.getBeansOfType(Quote.class).isEmpty()));
        enabled.run(ctx -> assertEquals(new Quote("east", 12), ctx.getBean(Quote.class)));
        enabled.withClassLoader(new FilteredClassLoader("com.fasterxml.jackson.databind"))
            .run(ctx -> assertTrue(ctx.getBeansOfType(Quote.class).isEmpty()));
    }
    @Test void userOverride() {
        enabled.withBean("custom", Quote.class, () -> new Quote("west", 3)).run(ctx -> {
            assertEquals(1, ctx.getBeansOfType(Quote.class).size());
            assertEquals(new Quote("west",3), ctx.getBean(Quote.class));
            assertFalse(ctx.containsBean("defaultQuote"));
            var report = ConditionEvaluationReport.get(ctx.getBeanFactory());
            var method = ShippingAutoConfiguration.class.getName() + "#defaultQuote";
            assertFalse(report.getConditionAndOutcomesBySource().get(method).isFullMatch());
        });
    }
    @Test void invalidBinding() {
        isolated.withPropertyValues("shipping.enabled=true","shipping.fee=free")
            .run(ctx -> {
                assertNotNull(ctx.getStartupFailure());
                assertTrue(ctx.getStartupFailure().toString().contains("shipping"));
            });
    }
}
