import java.util.concurrent.*;

public class Monitor {
    private boolean ready;
    private int value;
    private final CountDownLatch entered = new CountDownLatch(1);

    synchronized int take() throws InterruptedException {
        entered.countDown();
        long start = System.nanoTime();
        while (!ready) {
            wait(1000);
            if (!ready && System.nanoTime() - start > TimeUnit.SECONDS.toNanos(5))
                throw new AssertionError("missing signal");
        }
        return value;
    }

    void publish(Future<Integer> pending) {
        synchronized (this) {
            value = 42;
            ready = true;
            notifyAll();
            if (pending.isDone()) throw new AssertionError("returned before unlock");
        }
    }

    public static void main(String[] args) throws Exception {
        var box = new Monitor();
        try (var pool = Executors.newSingleThreadExecutor()) {
            var consumer = pool.submit(box::take);
            if (!box.entered.await(5, TimeUnit.SECONDS)) throw new AssertionError();
            box.publish(consumer);
            if (consumer.get(5, TimeUnit.SECONDS) != 42) throw new AssertionError();
            System.out.println("notify while locked: pending; after unlock: 42");
        }
    }
}
