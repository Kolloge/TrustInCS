import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class Compute {
    public static void main(String[] args) throws Exception {
        var map = new ConcurrentHashMap<String,Integer>();
        var calls = new AtomicInteger();
        var barrier = new CyclicBarrier(8);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var work = new java.util.ArrayList<Future<Integer>>();
            for (int i = 0; i < 8; i++) {
                work.add(pool.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    return map.computeIfAbsent("order", key -> calls.incrementAndGet());
                }));
            }
            for (var f : work) if (f.get() != 1) throw new AssertionError();
        }
        if (calls.get() != 1) throw new AssertionError();
        map.remove("order");
        map.computeIfAbsent("order", k -> { calls.incrementAndGet(); return null; });
        if (map.containsKey("order")) throw new AssertionError();
        try {
            map.computeIfAbsent("order", k -> { calls.incrementAndGet(); throw new IllegalStateException(); });
            throw new AssertionError();
        } catch (IllegalStateException expected) {
            if (map.containsKey("order")) throw new AssertionError();
        }
        int value = map.computeIfAbsent("order", k -> calls.incrementAndGet());
        if (value != 4) throw new AssertionError();
        System.out.println("8 callers -> 1 load; remove, null, failure, success -> calls=" + value);
    }
}
