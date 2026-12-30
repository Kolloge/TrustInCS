import java.util.concurrent.*;
import java.util.concurrent.locks.AbstractQueuedSynchronizer;

public class Gate extends AbstractQueuedSynchronizer {
    // One-shot shared gate. State only moves from 0 to 1.
    protected int tryAcquireShared(int ignored) { return getState() == 1 ? 1 : -1; }
    protected boolean tryReleaseShared(int ignored) { return compareAndSetState(0, 1); }
    boolean open() { return releaseShared(1); }
    boolean await(long ms) throws InterruptedException {
        return tryAcquireSharedNanos(1, TimeUnit.MILLISECONDS.toNanos(ms));
    }

    public static void main(String[] args) throws Exception {
        var gate = new Gate();
        if (gate.await(10)) throw new AssertionError("closed");
        try (var pool = Executors.newFixedThreadPool(3)) {
            var jobs = new java.util.ArrayList<Future<Boolean>>();
            for (int i = 0; i < 3; i++) jobs.add(pool.submit(() -> gate.await(8000)));
            long start = System.nanoTime();
            while (gate.getQueueLength() < 3) {
                if (System.nanoTime() - start > TimeUnit.SECONDS.toNanos(5))
                    throw new AssertionError("workers did not queue");
                Thread.sleep(1);
            }
            if (!gate.open() || gate.open()) throw new AssertionError("transition");
            for (var job : jobs) if (!job.get()) throw new AssertionError();
            if (!gate.await(0)) throw new AssertionError("late arrival");
            System.out.println("timeout before open; 3 passed; late arrival passed");
        }
    }
}
