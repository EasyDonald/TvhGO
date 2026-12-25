package com.easydonald.tvhgo;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 频道台标加载：内存缓存 + 磁盘缓存 + 并发限流 + 同 URL 去重 + 退避重试。
 *
 * 磁盘缓存位于应用私有目录 picons/，文件名是 URL 的 SHA-1；
 * 瞬时网络失败 / 限流不再永久拉黑，而是按指数退避冷却后自动重试，
 * 手动刷新或切换服务器时可立即重置失败冷却。
 */
public class ImageLoader {

    public interface Callback {
        void onLoaded(Bitmap bmp);
    }

    private static final int MAX_CACHE = 700;
    private static final int MAX_SIDE = 96;
    /** 全局最大并发下载数（兼顾可见区域优先与反代/服务器限流） */
    private static final int MAX_CONCURRENT_NET = 3;
    private static final long NOT_FOUND_COOLDOWN_MS = 10 * 60_000L;
    private static final long[] TRANSIENT_BACKOFF_MS = {
        10_000L, 30_000L, 90_000L, 5 * 60_000L
    };

    private static final class FailRecord {
        final int attempts;
        final long retryAfterMs;
        final boolean notFound;

        FailRecord(int attempts, long retryAfterMs, boolean notFound) {
            this.attempts = attempts;
            this.retryAfterMs = retryAfterMs;
            this.notFound = notFound;
        }
    }

    private static final class DownloadResult {
        final Bitmap bitmap;
        final boolean notFound;

        DownloadResult(Bitmap bitmap, boolean notFound) {
            this.bitmap = bitmap;
            this.notFound = notFound;
        }
    }

    private static ImageLoader instance;

    private final ConcurrentHashMap<String, FailRecord> failMap = new ConcurrentHashMap<String, FailRecord>();
    private final Map<String, List<Callback>> inFlight = new HashMap<String, List<Callback>>();
    private final Semaphore netLimiter = new Semaphore(MAX_CONCURRENT_NET, true);

    private int failCount = 0;

    private final Map<String, Bitmap> cache = new LinkedHashMap<String, Bitmap>(MAX_CACHE, 0.75f, true) {
        protected boolean removeEldestEntry(Map.Entry<String, Bitmap> eldest) {
            return size() > MAX_CACHE;
        }
    };

    private final ExecutorService uiPool = Executors.newFixedThreadPool(3);
    private final ExecutorService preloadPool = Executors.newFixedThreadPool(2);
    private final AtomicInteger preloadGen = new AtomicInteger(0);
    private final Handler ui = new Handler(Looper.getMainLooper());

    private String base = "";
    private String cfgBase = null, cfgUser = null, cfgPass = null;
    private HttpAuth authObj = null;
    private File diskDir = null;

    public static synchronized ImageLoader get() {
        if (instance == null) instance = new ImageLoader();
        return instance;
    }

    public void configure(Context ctx, String base, String user, String pass) {
        this.base = base;
        diskDir = new File(ctx.getCacheDir(), "picons");
        if (!diskDir.exists()) diskDir.mkdirs();

        boolean changed = !eq(cfgBase, base) || !eq(cfgUser, user) || !eq(cfgPass, pass);
        cfgBase = base;
        cfgUser = user;
        cfgPass = pass;
        if (changed) {
            synchronized (cache) {
                cache.clear();
            }
            failMap.clear();
            preloadGen.incrementAndGet();
        }
        authObj = new HttpAuth(user, pass);
    }

    private boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    /** 地址是否可尝试加载（"1"、file:// 这类无效值直接跳过） */
    public static boolean usable(String path) {
        if (path == null) return false;
        String p = path.trim();
        if (p.isEmpty() || !p.contains("/")) return false;
        if (p.startsWith("file://")) return false;
        return true;
    }

    /** 当前是否处于失败冷却期（过期后返回 false，自动允许重试） */
    public boolean isCoolingDown(String path) {
        if (path == null) return false;
        return isKeyCoolingDown(key(path));
    }

    private boolean isKeyCoolingDown(String k) {
        FailRecord rec = failMap.get(k);
        if (rec == null) return false;
        if (SystemClock.elapsedRealtime() >= rec.retryAfterMs) {
            return false;
        }
        return true;
    }

    /** 手动刷新时清空失败冷却，允许立即重新下载此前失败的台标 */
    public void resetFailures() {
        failMap.clear();
    }

    public int failCount() { return failCount; }

    /** 缓存键：相对地址补全为绝对地址，避免不同服务器同名相对路径串味 */
    public String key(String path) {
        if (path == null) return "";
        if (path.startsWith("http")) return path;
        return base + "/" + path;
    }

    public boolean has(String path) {
        if (path == null || path.isEmpty()) return false;
        String k = key(path);
        synchronized (cache) {
            if (cache.containsKey(k)) return true;
        }
        File f = diskFile(k);
        return f != null && f.exists() && f.length() > 0;
    }

    private Bitmap getFromMemory(String k) {
        synchronized (cache) {
            return cache.get(k);
        }
    }

    private void putInMemory(String k, Bitmap bmp) {
        if (bmp == null) return;
        synchronized (cache) {
            cache.put(k, bmp);
        }
    }

    /** 异步加载台标（可见 UI 优先，自动去重并发请求） */
    public void load(final String path, final Callback cb) {
        if (!usable(path) || cb == null) return;
        final String k = key(path);
        Bitmap cached = getFromMemory(k);
        if (cached != null) {
            cb.onLoaded(cached);
            return;
        }
        if (isKeyCoolingDown(k)) return;

        boolean shouldStart = false;
        synchronized (inFlight) {
            List<Callback> waiters = inFlight.get(k);
            if (waiters != null) {
                waiters.add(cb);
            } else {
                waiters = new ArrayList<Callback>(2);
                waiters.add(cb);
                inFlight.put(k, waiters);
                shouldStart = true;
            }
        }
        if (!shouldStart) return;

        uiPool.execute(new Runnable() {
            public void run() {
                Bitmap bmp = fetchInternal(path, k, false);
                deliverResult(k, bmp);
            }
        });
    }

    /** 后台温和预加载：低并发 + 轻微节流，避免冲垮反代/服务器，也不与前台争抢同一 URL */
    public void preload(final List<String> paths) {
        if (paths == null || paths.isEmpty()) return;
        final int gen = preloadGen.incrementAndGet();
        final List<String> pending = new ArrayList<String>();
        for (String p : paths) {
            if (usable(p) && !has(p) && !isCoolingDown(p)) {
                pending.add(p);
            }
        }
        if (pending.isEmpty()) return;

        final AtomicInteger remaining = new AtomicInteger(pending.size());
        final AtomicInteger succeeded = new AtomicInteger(0);
        for (final String path : pending) {
            preloadPool.execute(new Runnable() {
                public void run() {
                    try {
                        if (gen != preloadGen.get()) return;
                        final String k = key(path);
                        if (getFromMemory(k) != null || has(path) || isKeyCoolingDown(k)) return;

                        boolean shouldStart = false;
                        synchronized (inFlight) {
                            if (!inFlight.containsKey(k)) {
                                inFlight.put(k, new ArrayList<Callback>(1));
                                shouldStart = true;
                            }
                        }
                        if (!shouldStart) return;

                        Bitmap bmp = fetchInternal(path, k, true);
                        if (bmp != null) succeeded.incrementAndGet();
                        deliverResult(k, bmp);
                    } finally {
                        if (remaining.decrementAndGet() == 0 && gen == preloadGen.get()) {
                            AppLog.i("ICON", "台标预加载完成：成功 " + succeeded.get() + " / " + pending.size());
                        }
                    }
                }
            });
        }
    }

    private void deliverResult(String k, final Bitmap bmp) {
        final List<Callback> waiters;
        synchronized (inFlight) {
            waiters = inFlight.remove(k);
        }
        if (bmp == null || waiters == null || waiters.isEmpty()) return;
        ui.post(new Runnable() {
            public void run() {
                for (Callback c : waiters) {
                    c.onLoaded(bmp);
                }
            }
        });
    }

    /** 内部加载流程：内存 -> 磁盘 -> 限流网络下载（带瞬时错误单次重试与退避记录） */
    private Bitmap fetchInternal(String path, String k, boolean politePacing) {
        Bitmap mem = getFromMemory(k);
        if (mem != null) return mem;

        Bitmap disk = readDisk(k);
        if (disk != null) {
            failMap.remove(k);
            putInMemory(k, disk);
            return disk;
        }

        boolean acquired = false;
        try {
            netLimiter.acquire();
            acquired = true;
            if (politePacing) {
                Thread.sleep(30L);
            }
            DownloadResult res = download(path);
            if (res.bitmap == null && !res.notFound) {
                // 瞬时超时/连接重置：稍等 250ms 自动补救一次
                Thread.sleep(250L);
                res = download(path);
            }
            if (res.bitmap != null) {
                failMap.remove(k);
                writeDisk(k, res.bitmap);
                putInMemory(k, res.bitmap);
                return res.bitmap;
            }
            recordFailure(k, res.notFound);
            failCount++;
            return null;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return null;
        } finally {
            if (acquired) netLimiter.release();
        }
    }

    private void recordFailure(String k, boolean notFound) {
        FailRecord prev = failMap.get(k);
        int attempts = prev == null ? 1 : prev.attempts + 1;
        long cooldown;
        if (notFound) {
            cooldown = NOT_FOUND_COOLDOWN_MS;
        } else {
            int idx = Math.min(attempts - 1, TRANSIENT_BACKOFF_MS.length - 1);
            cooldown = TRANSIENT_BACKOFF_MS[idx];
        }
        failMap.put(k, new FailRecord(attempts, SystemClock.elapsedRealtime() + cooldown, notFound));
    }

    // ---------------- 磁盘缓存 ----------------

    private File diskFile(String path) {
        if (diskDir == null || path == null) return null;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] d = md.digest(path.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return new File(diskDir, sb.toString() + ".img");
        } catch (Exception e) {
            return null;
        }
    }

    private Bitmap readDisk(String path) {
        File f = diskFile(path);
        if (f == null || !f.exists() || f.length() == 0) return null;
        try {
            byte[] data = readAll(f);
            Bitmap bmp = decode(data);
            if (bmp == null) {
                // 损坏缓存文件直接清理，避免反复命中坏图
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    private void writeDisk(String path, Bitmap bmp) {
        File f = diskFile(path);
        if (f == null) return;
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        FileOutputStream os = null;
        try {
            os = new FileOutputStream(tmp);
            bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
            os.flush();
            os.close();
            os = null;
            if (!tmp.renameTo(f)) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        } catch (Exception ignored) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        } finally {
            try {
                if (os != null) os.close();
            } catch (Exception ignored) {
            }
        }
    }

    /** 磁盘缓存占用（字节） */
    public long diskBytes(Context ctx) {
        File dir = new File(ctx.getCacheDir(), "picons");
        long sum = 0;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) sum += f.length();
        }
        return sum;
    }

    public int diskCount(Context ctx) {
        File dir = new File(ctx.getCacheDir(), "picons");
        File[] files = dir.listFiles();
        return files == null ? 0 : files.length;
    }

    /** 清空内存与磁盘缓存（设置中手动触发） */
    public void clearDisk(Context ctx) {
        preloadGen.incrementAndGet();
        synchronized (cache) {
            cache.clear();
        }
        failMap.clear();
        failCount = 0;
        File dir = new File(ctx.getCacheDir(), "picons");
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) f.delete();
        }
    }

    // ---------------- 网络 ----------------

    private DownloadResult download(String path) {
        HttpURLConnection c = null;
        try {
            String url = path.startsWith("http") ? path : base + "/" + path;
            c = authObj == null
                    ? (HttpURLConnection) new URL(url).openConnection()
                    : authObj.open(url, "GET", null, 8000, 10000);
            int code = c.getResponseCode();
            if (code == 404 || code == 410) {
                return new DownloadResult(null, true);
            }
            if (code < 200 || code >= 300) {
                return new DownloadResult(null, false);
            }
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            Bitmap bmp = decode(bos.toByteArray());
            return new DownloadResult(bmp, false);
        } catch (Exception e) {
            return new DownloadResult(null, false);
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private Bitmap decode(byte[] data) {
        if (data == null || data.length == 0) return null;
        try {
            BitmapFactory.Options probe = new BitmapFactory.Options();
            probe.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, probe);
            int sample = 1;
            int maxSide = Math.max(probe.outWidth, probe.outHeight);
            while (maxSide > 0 && maxSide / sample > MAX_SIDE * 2) sample *= 2;

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length, opts);
            if (bmp == null) return null;

            int w = bmp.getWidth(), h = bmp.getHeight();
            int longest = Math.max(w, h);
            if (longest > MAX_SIDE) {
                float scale = (float) MAX_SIDE / longest;
                Bitmap scaled = Bitmap.createScaledBitmap(bmp,
                        Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)), true);
                if (scaled != bmp) bmp.recycle();
                bmp = scaled;
            }
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    private byte[] readAll(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        in.close();
        return bos.toByteArray();
    }
}
