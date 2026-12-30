import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class Scope {
    public static void main(String[] args) throws Exception {
        var ready = new CountDownLatch(1);
        var cancelled = new AtomicBoolean();
        try (var scope = new StructuredTaskScope.ShutdownOnFailure()) {
            scope.fork(() -> {
                ready.countDown();
                try {
                    Thread.sleep(10000);
                    return "stock";
                } catch (InterruptedException stop) {
                    cancelled.set(true);
                    throw stop;
                }
            });
            scope.fork(() -> {
                if (!ready.await(3, TimeUnit.SECONDS)) throw new AssertionError("stock not started");
                throw new IllegalStateException("price unavailable");
            });
            scope.join();
            try {
                scope.throwIfFailed();
                throw new AssertionError("expected failure");
            } catch (ExecutionException failure) {
                if (!(failure.getCause() instanceof IllegalStateException)) throw failure;
            }
        }
        if (!cancelled.get()) throw new AssertionError("stock not interrupted");
        System.out.println("price failed; stock interrupted; scope closed");
    }
}
