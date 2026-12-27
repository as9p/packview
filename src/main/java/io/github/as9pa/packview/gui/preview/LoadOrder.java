package io.github.as9pa.packview.gui.preview;

import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * One background thread that takes waiting tasks by {@link Kind}, and the newest first within a kind. So the pack under
 * the mouse loads before the ones the mouse passed on the way there, and before any full size sky. No Minecraft classes.
 */
final class LoadOrder {
    /** In the order they are taken. A pack's model is built on the vanilla one, so that comes first. */
    enum Kind { VANILLA, PACK, FULL_SKY }

    private final AtomicLong count = new AtomicLong();
    private final ThreadPoolExecutor thread;

    LoadOrder(ThreadFactory factory) {
        thread = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new PriorityBlockingQueue<Runnable>(), factory);
    }

    /** Any thread. */
    Task add(Kind kind, Runnable work) {
        Task task = new Task(kind, count.getAndIncrement(), work);
        thread.execute(task);
        return task;
    }

    /** Makes a waiting task the newest of its kind and returns it as queued now. One that already began stays as is. */
    Task again(Task task) {
        return thread.getQueue().remove(task) ? add(task.kind, task.work) : task;
    }

    static final class Task implements Runnable, Comparable<Task> {
        private final Kind kind;
        private final long number;
        private final Runnable work;

        Task(Kind kind, long number, Runnable work) {
            this.kind = kind;
            this.number = number;
            this.work = work;
        }

        @Override
        public void run() {
            work.run();
        }

        @Override
        public int compareTo(Task o) {
            int c = kind.compareTo(o.kind);
            return c != 0 ? c : Long.compare(o.number, number);
        }
    }
}
