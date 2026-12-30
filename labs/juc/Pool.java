import java.util.concurrent.*;

public class Pool {
    public static void main(String[] args) throws Exception {
        var started = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var pool = new ThreadPoolExecutor(1, 2, 1, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(1), new ThreadPoolExecutor.AbortPolicy());
        Callable<String> blocked = () -> {
            started.countDown();
            if (!release.await(8, TimeUnit.SECONDS)) throw new AssertionError("gate");
            return "done";
        };
        try {
            var first = pool.submit(blocked);
            var second = pool.submit(() -> "queued");
            var third = pool.submit(blocked);
            if (!started.await(5, TimeUnit.SECONDS)) throw new AssertionError("workers");
            if (pool.getQueue().size()!=1 || second.isDone()) throw new AssertionError("queue");
            try {
                pool.execute(() -> {});
                throw new AssertionError("expected rejection");
            } catch (RejectedExecutionException expected) {
                System.out.println("workers=2 queued=1 rejected=1");
            }
            pool.shutdown();
            release.countDown();
            if (!first.get().equals("done") || !second.get().equals("queued") ||
                    !third.get().equals("done")) throw new AssertionError();
            if (!pool.awaitTermination(5, TimeUnit.SECONDS)) throw new AssertionError();
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }
}
