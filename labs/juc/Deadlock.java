import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;

public class Deadlock {
    static final CyclicBarrier held = new CyclicBarrier(2);
    static final ConcurrentLinkedQueue<Throwable> failures = new ConcurrentLinkedQueue<>();

    static void transfer(ReentrantLock first, ReentrantLock second) {
        first.lock();
        try {
            held.await(5, TimeUnit.SECONDS);
            second.lockInterruptibly();
            try {
                // Both locks are held. No external side effect in this diagnostic test.
            } finally {
                second.unlock();
            }
        } catch (InterruptedException expected) {
            Thread.currentThread().interrupt();
        } catch (Throwable error) {
            failures.add(error);
        } finally {
            first.unlock();
        }
    }

    public static void main(String[] args) throws Exception {
        var bank = ManagementFactory.getThreadMXBean();
        if (!bank.isSynchronizerUsageSupported()) throw new UnsupportedOperationException();
        var a = new ReentrantLock();
        var b = new ReentrantLock();
        var left = Thread.ofPlatform().daemon().name("A-to-B").start(() -> transfer(a,b));
        var right = Thread.ofPlatform().daemon().name("B-to-A").start(() -> transfer(b,a));
        try {
            long start = System.nanoTime();
            for (;;) {
                long[] ids = bank.findDeadlockedThreads();
                if (ids != null && Arrays.stream(ids).anyMatch(id -> id == left.threadId())
                        && Arrays.stream(ids).anyMatch(id -> id == right.threadId())) break;
                if (System.nanoTime() - start > TimeUnit.SECONDS.toNanos(5))
                    throw new AssertionError("cycle not detected");
                Thread.sleep(10);
            }
            for (var info : bank.getThreadInfo(new long[]{left.threadId(), right.threadId()}))
                System.out.println(info.getThreadName() + " waits for " + info.getLockOwnerName());
        } finally {
            left.interrupt();
            right.interrupt();
            left.join(5000);
            right.join(5000);
        }
        if (!failures.isEmpty() || left.isAlive() || right.isAlive() || a.isLocked() || b.isLocked())
            throw new AssertionError(failures);
        System.out.println("cycle removed; both locks released");
    }
}
