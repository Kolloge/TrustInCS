import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class Fanout {
    public static void main(String[] args) throws Exception {
        var permits = new Semaphore(4);
        var active = new AtomicInteger();
        var peak = new AtomicInteger();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var tasks = new java.util.ArrayList<Future<?>>();
            for (int i = 0; i < 80; i++) {
                tasks.add(pool.submit(() -> {
                    permits.acquire();
                    try {
                        peak.accumulateAndGet(active.incrementAndGet(), Math::max);
                        Thread.sleep(20);
                    } finally {
                        active.decrementAndGet();
                        permits.release();
                    }
                    return null;
                }));
            }
            for (var task : tasks) task.get();
        }
        System.out.println("peak=" + peak + ", permits=" + permits.availablePermits());
        if (peak.get() > 4 || active.get() != 0 || permits.availablePermits() != 4)
            throw new AssertionError();
    }
}
