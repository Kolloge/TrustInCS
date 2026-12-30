import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class Atomics {
    public static void main(String[] args) throws Exception {
        var a = new Object();
        var b = new Object();
        var plain = new AtomicReference<>(a);
        var stamped = new AtomicStampedReference<>(a, 0);
        var seen = plain.get();
        int[] version = new int[1];
        var initial = stamped.get(version);

        try (var pool = Executors.newFixedThreadPool(4)) {
            pool.submit(() -> {
                plain.set(b);
                plain.set(a);
                stamped.set(b, 1);
                stamped.set(a, 2);
            }).get();
            if (!plain.compareAndSet(seen, b) || stamped.compareAndSet(initial, b, version[0], 3))
                throw new AssertionError("ABA");

            var stock = new AtomicInteger(500);
            var sales = new LongAdder();
            var retries = new LongAdder();
            Runnable buyer = () -> {
                for (;;) {
                    int old = stock.get();
                    if (old == 0) return;
                    if (stock.compareAndSet(old, old - 1)) sales.increment();
                    else retries.increment();
                }
            };
            var jobs = new java.util.ArrayList<Future<?>>();
            for (int i = 0; i < 4; i++) jobs.add(pool.submit(buyer));
            for (var job : jobs) job.get();
            if (sales.sum() != 500 || stock.get() != 0) throw new AssertionError();
            System.out.println("plain=true stamped=false sales=" + sales.sum() + " retries=" + retries.sum());
        }
    }
}
