import org.apache.rocketmq.client.consumer.rebalance.AllocateMessageQueueAveragely;
import org.apache.rocketmq.common.message.MessageQueue;
import java.util.*;
import java.util.stream.IntStream;

public class Allocation {
    static Map<Integer,String> assign(int queues, int clients) {
        var strategy = new AllocateMessageQueueAveragely();
        var mq = IntStream.range(0, queues).mapToObj(i -> new MessageQueue("orders","b",i)).toList();
        var ids = IntStream.range(0, clients).mapToObj(i -> "c"+i).sorted().toList();
        var owners = new TreeMap<Integer,String>();
        for (var id : ids) {
            var owned = strategy.allocate("group", id, mq, ids);
            for (var q : owned)
                if (owners.put(q.getQueueId(),id) != null) throw new AssertionError("overlap");
            System.out.println(id + " -> " + owned.stream().map(MessageQueue::getQueueId).toList());
        }
        if (owners.size()!=queues) throw new AssertionError("gap");
        return owners;
    }
    public static void main(String[] args) {
        var before = assign(8,3);
        var after = assign(8,4);
        var moved = before.keySet().stream().filter(i -> !before.get(i).equals(after.get(i))).toList();
        if (!moved.equals(List.of(2,4,5,6,7))) throw new AssertionError(moved);
        System.out.println("moved=" + moved);
        if (assign(2,3).containsValue("c2")) throw new AssertionError();
    }
}
