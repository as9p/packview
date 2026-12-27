package io.github.as9pa.packview.gui.preview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;

public class LoadOrderTest {
    private final LoadOrder order = new LoadOrder(r -> {
        Thread t = new Thread(r, "load-order-test");
        t.setDaemon(true);
        return t;
    });

    @Test
    public void vanillaThenNewestPackThenSkies() throws InterruptedException {
        List<String> ran = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch queued = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(6);
        hold(queued);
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

    @Test
    public void aPackAskedForAgainGoesFirstAndRunsOnce() throws InterruptedException {
        List<String> ran = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch queued = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(3);
        LoadOrder.Task running = hold(queued);
        LoadOrder.Task a = add(order, LoadOrder.Kind.PACK, "a", ran, done);
        add(order, LoadOrder.Kind.PACK, "b", ran, done);
        add(order, LoadOrder.Kind.PACK, "c", ran, done);
        a = order.again(a);
        a = order.again(a);
        assertSame("already running", running, order.again(running));
        queued.countDown();
        assertTrue(done.await(10, TimeUnit.SECONDS));
        assertEquals(Arrays.asList("a", "c", "b"), ran);
        assertSame("already done", a, order.again(a));
    }

    /** Holds the thread until {@code queued} is released, and returns once it is held. */
    private LoadOrder.Task hold(CountDownLatch queued) throws InterruptedException {
        CountDownLatch held = new CountDownLatch(1);
        LoadOrder.Task task = order.add(LoadOrder.Kind.PACK, () -> {
            held.countDown();
            try {
                queued.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        assertTrue(held.await(10, TimeUnit.SECONDS));
        return task;
    }

    private static LoadOrder.Task add(LoadOrder order, LoadOrder.Kind kind, String name, List<String> ran,
            CountDownLatch done) {
        return order.add(kind, () -> {
            ran.add(name);
            done.countDown();
        });
    }
}
