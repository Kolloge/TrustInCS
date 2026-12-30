import java.util.concurrent.*;

public class Starvation {
    public static void main(String[] args) throws Exception {
        var pool = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(2));
        var ready = new CountDownLatch(2);
        var finish = new CountDownLatch(1);
        Callable<Integer> parent = () -> {
            var child = pool.submit(() -> 21);
            try {
                return child.get(100, TimeUnit.MILLISECONDS);
            } catch (TimeoutException expected) {
                ready.countDown();
                // Keep both workers occupied until the observer captures the queue.
                if (!finish.await(5, TimeUnit.SECONDS)) throw new AssertionError("observer");
                return -1;
            }
        };
        try {
            // First occupy both workers: the parent tasks cannot start submitting children early.
            var start = new CyclicBarrier(2);
            Callable<Integer> paired = () -> { start.await(5, TimeUnit.SECONDS); return parent.call(); };
            var one = pool.submit(paired);
            var two = pool.submit(paired);
            if (!ready.await(5, TimeUnit.SECONDS) || pool.getQueue().size()!=2)
                throw new AssertionError("snapshot");
            System.out.println("parents=2 queued children=2");
            finish.countDown();
            // A worker must never free up before both timed waits ended.
            int a = one.get();
            int b = two.get();
            if (a != -1 || b != -1) throw new AssertionError();
            System.out.println("parent results=" + a + "," + b);
        } finally {
            finish.countDown();
            pool.shutdownNow();
        }
        try (var fixed = Executors.newFixedThreadPool(2)) {
            var a = CompletableFuture.supplyAsync(() -> 21, fixed);
            var b = CompletableFuture.supplyAsync(() -> 21, fixed);
            if (a.thenCombine(b, Integer::sum).get(5, TimeUnit.SECONDS)!=42) throw new AssertionError();
            System.out.println("composed=42");
        }
    }
}
