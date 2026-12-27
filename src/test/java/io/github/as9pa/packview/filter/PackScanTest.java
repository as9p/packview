package io.github.as9pa.packview.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class PackScanTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private File cacheDir;

    @Before
    public void setUp() {
        PackScan.reset();
        cacheDir = new File(tmp.getRoot(), "config/packview");
        PackScan.configure(cacheDir);
    }

    @After
    public void tearDown() {
        PackScan.reset();
    }

    private File stonePack(String name, int width) throws IOException {
        Map<String, byte[]> e = new LinkedHashMap<>();
        e.put("pack.mcmeta", TestPacks.MCMETA);
        e.put("assets/minecraft/textures/blocks/stone.png", TestPacks.png(width, width));
        return TestPacks.zip(new File(tmp.getRoot(), name), e);
    }

    private static PackResolution await(File pack) throws InterruptedException {
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<PackResolution> got = new AtomicReference<>();
        final AtomicReference<String> thread = new AtomicReference<>();
        PackScan.submit(pack, r -> {
            got.set(r);
            thread.set(Thread.currentThread().getName());
            latch.countDown();
        });
        assertTrue("result not delivered within 10 s", latch.await(10, TimeUnit.SECONDS));
        assertTrue(thread.get(), thread.get().startsWith("packview-scan-"));
        return got.get();
    }

    @Test
    public void scansOnTheBackgroundPoolAndWritesTheCache() throws Exception {
        File pack = stonePack("s32.zip", 32);
        assertEquals(PackResolution.textures(32), await(pack));

        File json = new File(cacheDir, "packs.json");
        long deadline = System.currentTimeMillis() + 10000;
        while (!json.isFile() && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertTrue("packs.json not written within 10 s", json.isFile());
        assertEquals(PackResolution.textures(32), new PackCache(json).lookup(PackCache.key(pack)));
    }

    @Test
    public void cachedValueIsServedWithoutRescanning() throws Exception {
        File pack = stonePack("s16.zip", 16);
        PackCache pre = new PackCache(new File(cacheDir, "packs.json"));
        pre.put(PackCache.key(pack), PackResolution.textures(64));   // deliberately wrong: proves the cache is trusted
        pre.flush();
        PackScan.reset();
        PackScan.configure(cacheDir);
        assertEquals(PackResolution.textures(64), await(pack));
    }

    @Test
    public void missingPackReportsUnknown() throws Exception {
        assertEquals(PackResolution.UNKNOWN, await(new File(tmp.getRoot(), "gone.zip")));
    }

    @Test
    public void colorsAreDeliveredBeforeTheResolution() throws Exception {
        Map<String, byte[]> e = new LinkedHashMap<>();
        e.put("pack.mcmeta", TestPacks.MCMETA);
        e.put(ColorScanner.SWORD, TestPacks.png(16, 16));
        File pack = TestPacks.zip(new File(tmp.getRoot(), "sword.zip"), e);
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<PackColors> colors = new AtomicReference<>();
        final AtomicReference<PackColors> seenAtResolution = new AtomicReference<>();
        PackScan.submit(pack, new ResolutionSink() {
            @Override
            public void acceptResolution(PackResolution resolution) {
                seenAtResolution.set(colors.get());
                latch.countDown();
            }

            @Override
            public void acceptColors(PackColors c) {
                colors.set(c);
            }
        });
        assertTrue("result not delivered within 10 s", latch.await(10, TimeUnit.SECONDS));
        assertNotNull(seenAtResolution.get());
        assertNotNull("sword texture present", seenAtResolution.get().sword);
        assertNull("no armor textures", seenAtResolution.get().armor);
    }

    @Test
    public void packThatCouldNotBeOpenedIsScannedAgainNextTime() throws Exception {
        // Named "32x", so only the colors need the zip opened.
        for (String name : new String[] {"half.zip", "half 32x.zip"}) {
            File pack = new File(tmp.getRoot(), name);
            byte[] whole = java.nio.file.Files.readAllBytes(stonePack("whole.zip", 16).toPath());
            byte[] half = java.util.Arrays.copyOf(whole, whole.length);
            java.util.Arrays.fill(half, whole.length / 2, whole.length, (byte) 0);
            TestPacks.write(pack, half);
            assertTrue(pack.setLastModified(1_600_000_000_000L));
            String key = PackCache.key(pack);
            await(pack);
            assertNull(name, onceFlushed("after-" + name).lookup(key));
        }
    }

    @Test
    public void folderPackIsReadAgainEachTime() throws Exception {
        File folder = new File(tmp.getRoot(), "folder");
        File stone = new File(folder, "assets/minecraft/textures/blocks/stone.png");
        TestPacks.write(stone, TestPacks.png(16, 16));
        assertTrue(folder.setLastModified(1_600_000_000_000L));
        assertEquals(PackResolution.textures(16), await(folder));
        TestPacks.write(stone, TestPacks.png(64, 64));
        assertTrue(folder.setLastModified(1_600_000_000_000L));
        assertEquals(PackResolution.textures(64), await(folder));
    }

    /** Scans one more good pack and returns the cache as written once that pack is in it. */
    private PackCache onceFlushed(String name) throws Exception {
        File good = stonePack(name.replace("32x", ""), 16);
        await(good);
        File json = new File(cacheDir, "packs.json");
        long deadline = System.currentTimeMillis() + 10000;
        while (System.currentTimeMillis() < deadline) {
            PackCache written = new PackCache(json);
            if (written.lookup(PackCache.key(good)) != null) {
                return written;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("packs.json not written within 10 s");
    }
}
