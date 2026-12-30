import java.util.concurrent.*;

public class Stages {
    public static void main(String[] args) throws Exception {
        var source = new CompletableFuture<Integer>();
        var quote = source.thenCompose(n -> CompletableFuture.completedFuture(n * 2));
        var view = quote.thenCombine(CompletableFuture.completedFuture(3), Integer::sum);
        if (!source.complete(4) || source.complete(99) || view.join()!=11) throw new AssertionError();

        var failed = CompletableFuture.failedFuture(new IllegalArgumentException("bad"));
        var slow = new CompletableFuture<Void>();
        var all = CompletableFuture.allOf(failed, slow);
        if (all.isDone()) throw new AssertionError("allOf returned early");
        slow.complete(null);
        if (!all.isCompletedExceptionally()) throw new AssertionError();

        try (var pool = Executors.newSingleThreadExecutor()) {
            var entered = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            var effect = new CompletableFuture<String>();
            var job = CompletableFuture.supplyAsync(() -> {
                entered.countDown();
                try {
                    if (!release.await(8, TimeUnit.SECONDS)) throw new AssertionError();
                } catch (InterruptedException ex) { throw new CompletionException(ex); }
                effect.complete("written");
                return "result";
            }, pool);
            try {
                if (!entered.await(5, TimeUnit.SECONDS)) throw new AssertionError();
                if (job.orTimeout(20, TimeUnit.MILLISECONDS) != job) throw new AssertionError();
                try {
                    job.get(5, TimeUnit.SECONDS);
                    throw new AssertionError();
                } catch (ExecutionException expected) {
                    if (!(expected.getCause() instanceof TimeoutException)) throw expected;
                }
            } finally { release.countDown(); }
            if (!"written".equals(effect.get(5, TimeUnit.SECONDS)) || !job.isCompletedExceptionally())
                throw new AssertionError();
        }
        System.out.println("combined=11 allOf waited; timeout then side effect");
    }
}
