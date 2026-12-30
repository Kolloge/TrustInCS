import java.util.concurrent.*;
import java.util.*;

public class Retention {
    static final ThreadLocal<String> request = new ThreadLocal<>();

    public static void main(String[] args) throws Exception {
        try (var pool = Executors.newSingleThreadExecutor()) {
            pool.submit(() -> request.set("A")).get();
            String stale = pool.submit(request::get).get();
            pool.submit(() -> {
                try { request.set("B"); }
                finally { request.remove(); }
            }).get();
            if (!"A".equals(stale) || pool.submit(request::get).get()!=null)
                throw new AssertionError();
            System.out.println("reused worker: stale=A, after remove=null");
        }
        var items = new ArrayList<>(List.of("A","B"));
        var visited = new ArrayList<String>();
        for (String item : items) {
            visited.add(item);
            items.remove(item);
        }
        if (!visited.equals(List.of("A")) || !items.equals(List.of("B"))) throw new AssertionError();
        var snapshot = new CopyOnWriteArrayList<>(items);
        var old = snapshot.iterator();
        snapshot.clear();
        if (!old.next().equals("B") || !snapshot.isEmpty()) throw new AssertionError();
        System.out.println("visited=" + visited + " remaining=" + items + " old=B live=[]");
    }
}
