import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.lang.ref.*;
import java.util.concurrent.*;

public class Probe {
    static volatile boolean ready;
    static int payload, starts;
    static volatile Object sink;
    static class Ticket {
        static final int ID = 41;
        static final int VALUE = ++starts;
    }
    static class Order {
        static int a = readB();
        static int b = 41;
        static int readB() { return b; }
    }
    static class Broken {
        static final int VALUE = Integer.parseInt("bad");
    }
    static class Copy extends ClassLoader {
        Class<?> define(byte[] bytes) {
            return defineClass(null, bytes, 0, bytes.length);
        }
    }
    static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }
    static void publish() throws Exception {
        var result = new FutureTask<>(() -> {
            while (!ready) Thread.onSpinWait();
            return payload;
        });
        Thread.startVirtualThread(result);
        payload = 41;
        ready = true;
        check(result.get(5, TimeUnit.SECONDS) == 41);
    }
    static void loading() throws Exception {
        check(Order.a == 0 && Order.b == 41);
        Class<?> c = Class.forName("Probe$Ticket", false, Probe.class.getClassLoader());
        check(Ticket.ID == 41 && starts == 0);
        var a = new FutureTask<>(() -> Ticket.VALUE);
        Thread.startVirtualThread(a);
        check(Ticket.VALUE == 1 && a.get() == 1 && starts == 1);
        try (var stream = c.getResourceAsStream("/Probe$Ticket.class")) {
            var bytes = stream.readAllBytes();
            var other = new Copy().define(bytes);
            check(other.getName().equals(c.getName()) && !c.isAssignableFrom(other));
        }
        try {
            sink = Broken.VALUE;
            throw new AssertionError();
        } catch (ExceptionInInitializerError expected) {
            check(expected.getCause() instanceof NumberFormatException);
        }
        try {
            sink = Broken.VALUE;
            throw new AssertionError();
        } catch (NoClassDefFoundError expected) {
            System.out.println("erroneous class");
        }
    }
    record Pair(int x, int y) {}
    static int local(int i) {
        var p = new Pair(i, i + 1);
        return p.y - p.x;
    }
    static int escape(int i) {
        var p = new Pair(i, i + 1);
        sink = p;
        return p.y - p.x;
    }
    static void jit() {
        var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        bean.setThreadAllocatedMemoryEnabled(true);
        for (int round = 0; round < 3; round++) {
            long before = bean.getCurrentThreadAllocatedBytes();
            int sum = 0;
            for (int i = 0; i < 500000; i++) sum += local(i);
            long mid = bean.getCurrentThreadAllocatedBytes();
            for (int i = 0; i < 500000; i++) sum += escape(i);
            long end = bean.getCurrentThreadAllocatedBytes();
            check(sum == 1000000 && ((Pair)sink).x == 499999);
            System.out.println("local=" + (mid-before) + " escape=" + (end-mid));
        }
    }
    static void pressure(int slots, int kb) {
        if (slots < 1 || kb < 1 || kb > 1024 || slots > 32768 / kb)
            throw new IllegalArgumentException("keep 1..32768 KiB");
        var ring = new byte[slots][];
        int count = 524288 / kb;
        for (int i = 0; i < count; i++) {
            var block = new byte[kb * 1024];
            block[0] = (byte)i;
            ring[i % slots] = block;
        }
        for (int i = count - slots; i < count; i++)
            check(ring[i % slots][0] == (byte)i);
        sink = ring;
        System.out.printf("payloadKiB=%d retainedKiB=%d%n", count*kb, slots*kb);
    }
    public static void main(String[] args) throws Exception {
        switch (args[0]) {
            case "publish" -> publish();
            case "load" -> loading();
            case "jit" -> jit();
            case "heap" -> pressure(Integer.parseInt(args[1]), Integer.parseInt(args[2]));
            case "roots" -> {
                Object value = new Object();
                var weak = new WeakReference<>(value);
                check(weak.refersTo(value));
                weak.clear();
                check(weak.get() == null);
                Reference.reachabilityFence(value);
            }
            case "native" -> {
                var pool = ManagementFactory.getPlatformMXBeans(java.lang.management.BufferPoolMXBean.class)
                    .stream().filter(b -> b.getName().equals("direct")).findFirst().orElseThrow();
                long before = pool.getTotalCapacity();
                sink = ByteBuffer.allocateDirect(8 << 20);
                long delta = pool.getTotalCapacity() - before;
                check(delta >= (8 << 20));
                System.out.println("direct delta=" + delta);
            }
            default -> throw new IllegalArgumentException(args[0]);
        }
        System.out.println("PASS " + args[0]);
    }
}
