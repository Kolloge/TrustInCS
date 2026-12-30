import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class Timers {
    public static void main(String[] args) throws Exception {
        try (var pool = new ScheduledThreadPoolExecutor(1)) {
            pool.setRemoveOnCancelPolicy(true);
            var distant = pool.schedule(() -> {}, 1, TimeUnit.DAYS);
            if (!distant.cancel(false) || !pool.getQueue().isEmpty()) throw new AssertionError();
            var calls = new AtomicInteger();
            var periodic = pool.scheduleAtFixedRate(() -> {
                if (calls.incrementAndGet() == 2) throw new IllegalStateException("second run");
            }, 0, 10, TimeUnit.MILLISECONDS);
            try {
                periodic.get(5, TimeUnit.SECONDS);
                throw new AssertionError();
            } catch (ExecutionException expected) {
                if (!(expected.getCause() instanceof IllegalStateException)) throw expected;
            } finally { periodic.cancel(false); }
            if (calls.get()!=2 || !periodic.isDone()) throw new AssertionError();
            System.out.println("distant removed; periodic stopped at call 2");
        }
    }
}
