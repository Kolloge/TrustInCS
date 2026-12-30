import java.util.HashMap;

// OpenJDK 21 implementation probe. Map.Entry implementations are not API guarantees.
public class Buckets {
    record Key(int id, int hash) {
        public int hashCode() { return hash; }
    }

    static long trees(HashMap<Key,Integer> map) {
        return map.entrySet().stream()
            .filter(e -> e.getClass().getSimpleName().equals("TreeNode")).count();
    }

    static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    public static void main(String[] args) {
        for (int capacity : new int[]{16, 64}) {
            var map = new HashMap<Key,Integer>(capacity);
            for (int i = 1; i <= 11; i++) {
                map.put(new Key(i, 1), i);
                if (i == 8) {
                    map.put(new Key(1, 1), 42);
                    check(map.size() == 8 && map.get(new Key(1, 1)) == 42);
                }
                if (i >= 8) {
                    long count = trees(map);
                    System.out.printf("initial=%d size=%d treeEntries=%d%n", capacity, i, count);
                    check(count == (i >= (capacity == 16 ? 11 : 9) ? i : 0));
                }
            }
        }

        var split = new HashMap<Key,Integer>(64);
        for (int i = 0; i < 10; i++) split.put(new Key(i, i < 5 ? 1 : 65), i);
        for (int i = 2; i <= 39; i++) split.put(new Key(100+i, i), i);
        check(split.size() == 48 && trees(split) == 10);
        split.put(new Key(140, 40), 40);
        check(split.size() == 49 && trees(split) == 0);
        for (int i = 0; i < 10; i++) check(split.get(new Key(i, i < 5 ? 1 : 65)) == i);
        System.out.println("resize 64 -> 128: tree(10) -> list(5) + list(5)");
    }
}
