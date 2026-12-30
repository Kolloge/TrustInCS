import java.util.List;
import org.apache.rocketmq.client.impl.consumer.ProcessQueue;
import org.apache.rocketmq.common.message.MessageExt;

public class Offsets {
    static MessageExt message(long offset) {
        var msg = new MessageExt();
        msg.setQueueOffset(offset);
        msg.setBody(new byte[]{1});
        return msg;
    }

    public static void main(String[] args) {
        var queue = new ProcessQueue();
        var first = message(18);
        var middle = message(19);
        var last = message(20);
        queue.putMessage(List.of(first, middle, last));
        for (var msg : List.of(middle, first, last)) {
            long next = queue.removeMessage(List.of(msg));
            long expected = switch ((int)msg.getQueueOffset()) {
                case 19 -> 18;
                case 18 -> 20;
                default -> 21;
            };
            if (next != expected) throw new AssertionError(next);
            System.out.println("completed=" + msg.getQueueOffset() + " next=" + next);
        }
    }
}
