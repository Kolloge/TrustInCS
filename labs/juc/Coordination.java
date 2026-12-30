import java.util.concurrent.*;

public class Coordination {
    public static void main(String[] args) throws Exception {
        var done = new CountDownLatch(2);
        done.countDown();
        if (done.await(0, TimeUnit.SECONDS)) throw new AssertionError();
        done.countDown();
        done.countDown();
        if (!done.await(0, TimeUnit.SECONDS)) throw new AssertionError();

        var limit = new Semaphore(1, true);
        limit.acquire();
        try {
            if (limit.tryAcquire()) throw new AssertionError();
        } finally { limit.release(); }
        if (limit.availablePermits() != 1) throw new AssertionError();

        var barrier = new CyclicBarrier(2);
        try {
            barrier.await(10, TimeUnit.MILLISECONDS);
            throw new AssertionError();
        } catch (TimeoutException expected) {
            if (!barrier.isBroken()) throw new AssertionError();
        }
        try {
            barrier.await();
            throw new AssertionError();
        } catch (BrokenBarrierException expected) { barrier.reset(); }
        try (var pool = Executors.newSingleThreadExecutor()) {
            var other = pool.submit(() -> barrier.await(5, TimeUnit.SECONDS));
            if (barrier.await(5, TimeUnit.SECONDS) + other.get() != 1) throw new AssertionError();
        }

        var phaser = new Phaser(2);
        phaser.arriveAndDeregister();
        if (phaser.getPhase() != 0 || phaser.getRegisteredParties() != 1) throw new AssertionError();
        if (phaser.arriveAndAwaitAdvance() != 1) throw new AssertionError();
        phaser.arriveAndDeregister();
        if (!phaser.isTerminated()) throw new AssertionError();
        System.out.println("latch=0 permits=1 barrier recovered; phaser terminated");
    }
}
