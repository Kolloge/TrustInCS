package lab;

import java.util.*;
import java.util.concurrent.Callable;
import jakarta.servlet.http.*;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MvcTest {
    static class InvalidQuantity extends RuntimeException {}
    record Input(int quantity) {}
    record Receipt(long id, int total) {}

    @RestController
    static class Orders {
        final List<String> trace;
        Orders(List<String> trace) { this.trace = trace; }
        @PostMapping(path="/orders/{id}", consumes="application/json", produces="application/json")
        Receipt buy(@PathVariable("id") long id, @RequestParam(name="price", defaultValue="5") int price,
                    @RequestBody Input input) {
            trace.add("handler");
            if (input.quantity() <= 0) throw new InvalidQuantity();
            return new Receipt(id, Math.multiplyExact(price, input.quantity()));
        }
        @GetMapping("/async") Callable<String> later() { return () -> "ready"; }
    }

    @RestControllerAdvice
    static class Advice {
        @ExceptionHandler(InvalidQuantity.class)
        ResponseEntity<String> invalid() {
            return ResponseEntity.unprocessableEntity().body("invalid");
        }
    }

    record Probe(String name, List<String> trace) implements AsyncHandlerInterceptor {
        public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
            trace.add(name + ".pre");
            if (name.equals("B") && req.getHeader("X-Stop") != null) {
                res.setStatus(403);
                return false;
            }
            return true;
        }
        public void postHandle(HttpServletRequest req, HttpServletResponse res, Object handler,
                               ModelAndView view) { trace.add(name + ".post"); }
        public void afterCompletion(HttpServletRequest req, HttpServletResponse res, Object handler,
                                    Exception error) { trace.add(name + ".end:" + (error == null)); }
        public void afterConcurrentHandlingStarted(HttpServletRequest req, HttpServletResponse res,
                                                    Object handler) { trace.add(name + ".async"); }
    }

    @Configuration(proxyBeanMethods=false)
    @EnableWebMvc
    static class Web implements WebMvcConfigurer {
        final List<String> trace = new ArrayList<>();
        @Bean Orders orders() { return new Orders(trace); }
        @Bean Advice advice() { return new Advice(); }
        public void addInterceptors(InterceptorRegistry registry) {
            registry.addInterceptor(new Probe("A", trace));
            registry.addInterceptor(new Probe("B", trace));
        }
    }

    AnnotationConfigWebApplicationContext ctx;
    MockMvc mvc;
    List<String> trace;
    @BeforeEach void open() {
        ctx = new AnnotationConfigWebApplicationContext();
        ctx.setServletContext(new MockServletContext());
        ctx.register(Web.class);
        ctx.refresh();
        trace = ctx.getBean(Web.class).trace;
        mvc = MockMvcBuilders.webAppContextSetup(ctx).build();
    }
    @AfterEach void close() { ctx.close(); }
    @Test void dispatch() throws Exception {
        mvc.perform(post("/orders/42").contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":3}"))
            .andExpect(status().isOk()).andExpect(content().string("{\"id\":42,\"total\":15}"));
        assertEquals(List.of("A.pre","B.pre","handler","B.post","A.post","B.end:true","A.end:true"), trace);
    }
    @Test void shortCircuit() throws Exception {
        mvc.perform(post("/orders/42").header("X-Stop","1").contentType(MediaType.APPLICATION_JSON))
            .andExpect(status().isForbidden());
        assertEquals(List.of("A.pre","B.pre","A.end:true"), trace);
    }
    @Test void bindingAndNegotiation() throws Exception {
        mvc.perform(post("/orders/x").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/orders/42").contentType(MediaType.APPLICATION_JSON).content("{"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/orders/42").contentType(MediaType.TEXT_PLAIN).content("3"))
            .andExpect(status().isUnsupportedMediaType());
        mvc.perform(post("/orders/42").contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_XML))
            .andExpect(status().isNotAcceptable());
        mvc.perform(get("/orders/42")).andExpect(status().isMethodNotAllowed());
        assertFalse(trace.contains("handler"));
    }
    @Test void exceptionResolution() throws Exception {
        var result = mvc.perform(post("/orders/42").contentType(MediaType.APPLICATION_JSON)
                .content("{\"quantity\":0}")).andExpect(status().is(422)).andReturn();
        assertInstanceOf(InvalidQuantity.class, result.getResolvedException());
        assertEquals(List.of("A.pre","B.pre","handler","B.end:true","A.end:true"), trace);
    }
    @Test void redispatch() throws Exception {
        var pending = mvc.perform(get("/async")).andExpect(request().asyncStarted()).andReturn();
        assertEquals(List.of("A.pre","B.pre","B.async","A.async"), trace);
        trace.clear();
        mvc.perform(asyncDispatch(pending)).andExpect(status().isOk()).andExpect(content().string("ready"));
        assertEquals(List.of("A.pre","B.pre","B.post","A.post","B.end:true","A.end:true"), trace);
    }
}
