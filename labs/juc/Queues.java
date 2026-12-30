import java.util.concurrent.*;

public class Queues {
    public static void main(String[] args) throws Exception {
        var q = new ArrayBlockingQueue<String>(1);
        q.put("A");
        if (q.offer("B", 10, TimeUnit.MILLISECONDS)) throw new AssertionError();
        if (!q.take().equals("A") || !q.offer("B")) throw new AssertionError();

        var handoff = new SynchronousQueue<String>();
        if (handoff.offer("lost")) throw new AssertionError();
        try (var pool = Executors.newSingleThreadExecutor()) {
            var receive = pool.submit(() -> handoff.poll(5, TimeUnit.SECONDS));
            if (!handoff.offer("ticket", 5, TimeUnit.SECONDS)) throw new AssertionError();
            if (!"ticket".equals(receive.get()) || !handoff.isEmpty()) throw new AssertionError();
        }

        var transfer = new LinkedTransferQueue<String>();
        if (transfer.tryTransfer("C") || !transfer.isEmpty()) throw new AssertionError();
        transfer.put("D");
        if (!transfer.take().equals("D")) throw new AssertionError();
        System.out.println("bounded=full then accepted; handoff=ticket; unmatched transfer not retained");
    }
}
