public class Heap {
    static volatile byte[][] retained;

    public static void main(String[] args) {
        retained = new byte[Integer.parseInt(args[0])][];
        for (int i = 0; i < 2048; i++) {
            retained[i % retained.length] = new byte[256 * 1024];
        }
    }
}
