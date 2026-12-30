import java.util.concurrent.locks.*;

public class ReadWrite {
    static int x = 1, y = 1;
    public static void main(String[] args) {
        var rw = new ReentrantReadWriteLock();
        var read = rw.readLock();
        var write = rw.writeLock();
        read.lock();
        try {
            if (write.tryLock()) throw new AssertionError("upgrade");
        } finally { read.unlock(); }
        write.lock();
        try {
            x = y = 2;
            read.lock();
        } finally { write.unlock(); }
        try {
            if (rw.isWriteLocked() || rw.getReadHoldCount()!=1) throw new AssertionError();
        } finally { read.unlock(); }

        var sl = new StampedLock();
        long stamp = sl.tryOptimisticRead();
        int a = x;
        // Force a writer between the two loads without relying on scheduling.
        long writer = sl.writeLock();
        try { x = y = 3; }
        finally { sl.unlockWrite(writer); }
        int b = y;
        if (sl.validate(stamp) || a == b) throw new AssertionError("stale read");
        System.out.println("discard=" + a + "," + b);
        long fallback = sl.readLock();
        try { a = x; b = y; }
        finally { sl.unlockRead(fallback); }
        if (a != 3 || b != 3) throw new AssertionError();
        System.out.println("upgrade=false downgrade=true fallback=" + a + "," + b);
    }
}
