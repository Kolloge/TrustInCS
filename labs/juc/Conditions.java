import java.util.concurrent.*;
import java.util.concurrent.locks.*;

public class Conditions {
    public static void main(String[] args) throws Exception {
        var lock = new ReentrantLock(true);
        var changed = lock.newCondition();
        var entered = new CountDownLatch(1);
        int[] slot = {0};
        try (var pool = Executors.newSingleThreadExecutor()) {
            var result = pool.submit(() -> {
                lock.lock();
                lock.lock();
                try {
                    entered.countDown();
                    long left = TimeUnit.SECONDS.toNanos(8);
                    while (slot[0] == 0) {
                        if (left <= 0) throw new AssertionError("timeout");
                        left = changed.awaitNanos(left);
                    }
                    if (lock.getHoldCount() != 2) throw new AssertionError();
                    return slot[0];
                } finally {
                    lock.unlock();
                    lock.unlock();
                }
            });
            if (!entered.await(5, TimeUnit.SECONDS)) throw new AssertionError();
            lock.lock();
            try {
                if (!lock.hasWaiters(changed)) throw new AssertionError("condition queue");
                slot[0] = 42;
                changed.signal();
                if (lock.hasWaiters(changed) || result.isDone()) throw new AssertionError("transfer");
            } finally { lock.unlock(); }
            if (result.get(5, TimeUnit.SECONDS) != 42) throw new AssertionError();
            System.out.println("condition -> sync queue -> hold count 2; value=42");
        }
    }
}
