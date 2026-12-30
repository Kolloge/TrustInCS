import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

public class Parking {
    public static void main(String[] args) throws Exception {
        var arrived = new CountDownLatch(1);
        var released = new AtomicBoolean();
        var result = new CompletableFuture<Boolean>();
        var worker = Thread.ofPlatform().daemon().start(() -> {
            arrived.countDown();
            while (!released.get()) {
                LockSupport.park(Parking.class);
                if (Thread.currentThread().isInterrupted()) {
                    result.complete(false);
                    return;
                }
            }
            result.complete(true);
        });
        try {
            if (!arrived.await(5, TimeUnit.SECONDS)) throw new AssertionError();
            LockSupport.unpark(worker);
            LockSupport.unpark(worker);
            if (result.isDone()) throw new AssertionError("signal is not the predicate");
            released.set(true);
            LockSupport.unpark(worker);
            if (!result.get(5, TimeUnit.SECONDS)) throw new AssertionError();
        } finally { worker.interrupt(); }
        Thread.currentThread().interrupt();
        LockSupport.park();
        if (!Thread.interrupted()) throw new AssertionError("park cleared interrupt");
        System.out.println("predicate released; park preserved interrupt");
    }
}
