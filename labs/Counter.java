import java.util.concurrent.*;

public class Counter {
    public static void main(String[] args) throws Exception {
        var counts = new ConcurrentHashMap<String, Integer>();
        var barrier = new CyclicBarrier(2);
        Callable<Void> increment = () -> {
            int old = counts.getOrDefault("split", 0);
            barrier.await(5, TimeUnit.SECONDS);
            counts.put("split", old + 1);
            counts.merge("atomic", 1, Integer::sum);
            return null;
        };
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = pool.submit(increment);
            var second = pool.submit(increment);
            first.get();
            second.get();
        }
        System.out.println(counts);
        if (counts.get("split") != 1 || counts.get("atomic") != 2)
            throw new AssertionError(counts);
    }
}
