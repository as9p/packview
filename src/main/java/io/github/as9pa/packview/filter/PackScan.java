package io.github.as9pa.packview.filter;

import io.github.as9pa.packview.Log;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Queues one resolution and color scan per pack on a small background pool: cache hit, or scan then write-through.
 * Never cached: a folder pack, as editing a file inside does not change the folder's own size and time, and a pack that
 * could not be opened, as it may only have been still downloading.
 * The cache file is flushed by a task queued behind the scans, so a cold start writes it a few times at most.
 */
public final class PackScan {
    private static final Object LOCK = new Object();
    private static PackCache cache;
    private static final AtomicBoolean FLUSH_QUEUED = new AtomicBoolean();
    private static ExecutorService pool;

    private PackScan() {}

    /** Points the cache at {@code cacheDir/packs.json}. First call wins; later calls are ignored. */
    public static void configure(File cacheDir) {
        synchronized (LOCK) {
            if (cache == null) {
                cache = new PackCache(new File(cacheDir, "packs.json"));
            }
        }
    }

    public static void submit(final File pack, final ResolutionSink sink) {
        final PackCache c;
        synchronized (LOCK) {
            c = cache;
        }
        if (c == null) {
            throw new IllegalStateException("PackScan.configure was not called");
        }
        pool().execute(new Runnable() {
            @Override
            public void run() {
                PackResolution r;
                PackColors colors;
                try {
                    String key = pack.isDirectory() ? null : PackCache.key(pack);
                    PackCache.Entry hit = key == null ? null : c.lookupEntry(key);
                    if (hit != null) {
                        r = hit.resolution;
                        colors = hit.colors;
                    } else {
                        r = ResolutionScanner.scanOrNull(pack);
                        colors = colors(pack);
                        if (key != null && r != null && colors != null) {
                            c.put(key, r, colors);
                            scheduleFlush(c);
                        }
                        r = r == null ? PackResolution.UNKNOWN : r;
                        colors = colors == null ? PackColors.NONE : colors;
                    }
                } catch (RuntimeException | OutOfMemoryError e) {
                    // The color filter waits for every pack, so a failed one must report too.
                    Log.LOG.debug("packview: scan failed for {}: {}", pack.getName(), e.toString());
                    r = PackResolution.UNKNOWN;
                    colors = PackColors.NONE;
                }
                // Colors first: a non-null resolution is what tells readers the scan has finished.
                sink.acceptColors(colors);
                sink.acceptResolution(r);
            }
        });
    }

    /** Null when they could not be read; one huge texture must not cost the pack its resolution as well. */
    private static PackColors colors(File pack) {
        try {
            return ColorScanner.scanOrNull(pack);
        } catch (OutOfMemoryError e) {
            Log.LOG.debug("packview: color scan ran out of memory for {}", pack.getName());
            return null;
        }
    }

    private static void scheduleFlush(final PackCache c) {
        if (FLUSH_QUEUED.compareAndSet(false, true)) {
            pool().execute(new Runnable() {
                @Override
                public void run() {
                    FLUSH_QUEUED.set(false);
                    c.flush();
                }
            });
        }
    }

    /** clamp(cores - 1, 1, 4). */
    static int threadCount(int cores) {
        return Math.max(1, Math.min(4, cores - 1));
    }

    private static ExecutorService pool() {
        synchronized (LOCK) {
            if (pool == null) {
                int threads = threadCount(Runtime.getRuntime().availableProcessors());
                pool = Executors.newFixedThreadPool(threads, new ThreadFactory() {
                    private final AtomicInteger n = new AtomicInteger();

                    @Override
                    public Thread newThread(Runnable r) {
                        Thread t = new Thread(r, "packview-scan-" + n.incrementAndGet());
                        t.setDaemon(true);
                        t.setPriority(Thread.MIN_PRIORITY);
                        return t;
                    }
                });
            }
            return pool;
        }
    }

    /** Tests only. */
    static void reset() {
        synchronized (LOCK) {
            cache = null;
        }
        FLUSH_QUEUED.set(false);
    }
}
