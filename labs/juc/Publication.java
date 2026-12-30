import java.util.concurrent.*;

public class Publication {
    static int payload;
    static volatile boolean ready;
    static volatile int counter;

    static void increment(CyclicBarrier bothRead) throws Exception {
        int local = counter;
        bothRead.await(5, TimeUnit.SECONDS);
        counter = local + 1;
    }

    public static void main(String[] args) throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            var reader = pool.submit(() -> {
                long start = System.nanoTime();
                while (!ready) {
                    if (System.nanoTime() - start > TimeUnit.SECONDS.toNanos(5))
                        throw new AssertionError("reader timed out");
                    Thread.onSpinWait();
                }
                return payload;
            });
            payload = 42;
            ready = true;
            if (reader.get() != 42) throw new AssertionError();

            var bothRead = new CyclicBarrier(2);
            Callable<Void> task = () -> { increment(bothRead); return null; };
            var a = pool.submit(task);
            var b = pool.submit(task);
            a.get();
            b.get();
            if (counter != 1) throw new AssertionError();
            System.out.println("published=42 split-increment=" + counter);
        }
    }
}
