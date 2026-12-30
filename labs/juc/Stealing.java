import java.util.concurrent.*;
import java.util.concurrent.atomic.LongAdder;

public class Stealing extends RecursiveTask<Long> {
    final int from, to, threshold;
    final LongAdder leaves;
    Stealing(int from, int to, int threshold, LongAdder leaves) {
        this.from = from;
        this.to = to;
        this.threshold = threshold;
        this.leaves = leaves;
    }
    protected Long compute() {
        if (to - from <= threshold) {
            leaves.increment();
            long sum = 0;
            for (int i = from; i < to; i++) sum += i;
            return sum;
        }
        int middle = from + (to - from) / 2;
        var left = new Stealing(from, middle, threshold, leaves);
        left.fork();
        long right = new Stealing(middle, to, threshold, leaves).compute();
        return right + left.join();
    }
    public static void main(String[] args) {
        for (int threshold : new int[]{1024, 16384}) {
            try (var pool = new ForkJoinPool(4)) {
                var leaves = new LongAdder();
                int n = 1 << 20;
                long result = pool.invoke(new Stealing(0, n, threshold, leaves));
                if (result != (long)n * (n-1)/2 || leaves.sum() != n/threshold)
                    throw new AssertionError();
                System.out.println("leaves=" + leaves.sum() + " steals=" + pool.getStealCount());
            }
        }
    }
}
