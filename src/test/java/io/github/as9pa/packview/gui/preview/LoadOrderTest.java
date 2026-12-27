package io.github.as9pa.packview.gui.preview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;

public class LoadOrderTest {
    @Test
    public void vanillaThenNewestPackThenSkies() throws InterruptedException {
        LoadOrder order = new LoadOrder(r -> {
            Thread t = new Thread(r, "load-order-test");
            t.setDaemon(true);
            return t;
        });
        List<String> ran = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch queued = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(6);
        // Holds the thread until everything below waits in the queue.
        order.add(LoadOrder.Kind.PACK, () -> {
            try {
                queued.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        add(order, LoadOrder.Kind.FULL_SKY, "old sky", ran, done);
        add(order, LoadOrder.Kind.PACK, "first passed", ran, done);
        add(order, LoadOrder.Kind.PACK, "second passed", ran, done);
        add(order, LoadOrder.Kind.VANILLA, "vanilla", ran, done);
        add(order, LoadOrder.Kind.FULL_SKY, "new sky", ran, done);
        add(order, LoadOrder.Kind.PACK, "hovered", ran, done);
        queued.countDown();
        assertTrue(done.await(10, TimeUnit.SECONDS));
        assertEquals(Arrays.asList("vanilla", "hovered", "second passed", "first passed", "new sky", "old sky"), ran);
    }

    private static void add(LoadOrder order, LoadOrder.Kind kind, String name, List<String> ran, CountDownLatch done) {
        order.add(kind, () -> {
            ran.add(name);
            done.countDown();
        });
    }
}
