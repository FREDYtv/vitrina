package app.vitrina;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Загрузчик картинок. На диск попадают не оригиналы (скриншоты весят мегабайты), а уменьшенные
 * копии в WebP под три сценария: иконка, миниатюра скриншота, полноэкранный просмотр.
 * Размер диска ограничен лимитом из настроек, лишнее удаляется (старые — первыми).
 */
public class Img {
    private static final int ICON = 0, SHOT = 1, FULL = 2;
    private static final int[][] BOX = {{320, 320}, {512, 896}, {1440, 2880}};
    private static final boolean[] COVER = {true, true, false};
    private static final int[] QUALITY = {88, 80, 82};
    private static final int MAX_DOWNLOAD = 16 * 1024 * 1024;

    // свой пул: лавина иконок не должна занимать потоки, нужные для запросов к API
    private static final ExecutorService pool = Executors.newFixedThreadPool(4);
    private static final AtomicInteger writes = new AtomicInteger();

    private static final LruCache<String, Bitmap> mem =
            new LruCache<String, Bitmap>(Math.min((int) (Runtime.getRuntime().maxMemory() / 8), 48 * 1024 * 1024)) {
                @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
            };

    static File dir() {
        File d = new File(App.inst.getCacheDir(), "img");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static long cacheSize() { return CacheTrim.size(dir()); }

    static void clearCache() {
        File[] fs = dir().listFiles();
        if (fs != null) for (File f : fs) f.delete();
        mem.evictAll();
    }

    static void trimAsync() {
        pool.execute(new Runnable() {
            @Override public void run() { CacheTrim.trim(dir(), Prefs.imgCacheMb() * 1024L * 1024L); }
        });
    }

    /** Экономия трафика включена прямо сейчас: режим «Всегда» либо «В платных сетях» и сеть платная. */
    static boolean saving() {
        int m = Prefs.dataSaver();
        return m == 2 || (m == 1 && Util.isMetered(App.inst));
    }

    private static boolean onDisk(String url, int kind) {
        try {
            File f = new File(dir(), hash(url) + "_" + kind + ".w");
            return f.exists() && f.length() > 0;
        } catch (Throwable t) { return false; }
    }

    static void icon(ImageView v, String url) { load(v, url, ICON); }
    static void shot(ImageView v, String url) { load(v, url, SHOT); }
    static void full(ImageView v, String url) { load(v, url, FULL); }

    private static void load(final ImageView v, final String url, final int kind) {
        final String key = url == null ? "" : url + "#" + kind;   // kind в теге: один и тот же URL для иконки и скриншота — разные картинки
        v.setTag(key);
        v.setImageDrawable(null);
        if (url == null || url.isEmpty()) return;
        Bitmap hit = mem.get(key);
        if (hit != null) { v.setImageBitmap(hit); return; }
        pool.execute(new Runnable() {
            @Override public void run() {
                if (!key.equals(v.getTag())) return;       // вью уже переиспользовано под другую картинку
                if (kind == SHOT && (saving() || Prefs.fast()) && !onDisk(url, kind)) return;   // быстрый режим: скриншоты — только по нажатию
                final Bitmap b = fetch(url, kind);
                if (b == null) return;
                mem.put(key, b);
                App.main.post(new Runnable() {
                    @Override public void run() {
                        if (key.equals(v.getTag())) {
                            v.setImageBitmap(b);
                            if (!Prefs.fast()) {
                                v.setAlpha(0f);
                                v.animate().alpha(1f).setDuration(160).start();
                            }
                        }
                    }
                });
            }
        });
    }

    private static BitmapFactory.Options opts(int kind) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inPreferredConfig = kind == ICON ? Bitmap.Config.ARGB_8888 : Bitmap.Config.RGB_565;   // скриншоты без альфы — вдвое меньше памяти
        return o;
    }

    private static Bitmap fetch(String url, int kind) {
        try {
            File f = new File(dir(), hash(url) + "_" + kind + ".w");
            if (f.exists() && f.length() > 0) {
                Bitmap b = BitmapFactory.decodeFile(f.getPath(), opts(kind));
                if (b != null) {
                    long now = System.currentTimeMillis();
                    if (now - f.lastModified() > 3600_000L) f.setLastModified(now);   // «использовано недавно» для очистки
                    return b;
                }
                f.delete();
            }
            byte[] raw = download(url);
            if (raw == null) return null;
            Bitmap b = scaled(raw, kind);
            if (b == null) return null;
            write(f, b, kind);
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Bitmap scaled(byte[] raw, int kind) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(raw, 0, raw.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        int[] t = ImgMath.target(bounds.outWidth, bounds.outHeight, BOX[kind][0], BOX[kind][1], COVER[kind]);
        BitmapFactory.Options o = opts(kind);
        o.inSampleSize = ImgMath.sample(bounds.outWidth, bounds.outHeight, t[0], t[1]);
        Bitmap b = BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
        if (b == null) return null;
        if (b.getWidth() > t[0] || b.getHeight() > t[1]) {
            Bitmap s = Bitmap.createScaledBitmap(b, t[0], t[1], true);
            if (s != b) b.recycle();
            b = s;
        }
        return b;
    }

    @SuppressWarnings("deprecation")
    private static void write(File f, Bitmap b, int kind) {
        File tmp = new File(f.getPath() + "." + Thread.currentThread().getId() + ".tmp");
        try {
            Bitmap.CompressFormat fmt = Build.VERSION.SDK_INT >= 30 ? Bitmap.CompressFormat.WEBP_LOSSY : Bitmap.CompressFormat.WEBP;
            try (FileOutputStream out = new FileOutputStream(tmp)) { b.compress(fmt, QUALITY[kind], out); }
            if (!tmp.renameTo(f)) tmp.delete();
            if (writes.incrementAndGet() % 20 == 0) trimAsync();
        } catch (Throwable t) {
            tmp.delete();
        }
    }

    private static byte[] download(String url) throws Exception {
        HttpURLConnection c = Http.open(url);
        try {
            c.setConnectTimeout(10000);
            c.setReadTimeout(20000);
            Http.cdnHeaders(c);
            if (c.getResponseCode() != 200) return null;
            long len = Http.contentLength(c);
            if (len > MAX_DOWNLOAD) return null;
            ByteArrayOutputStream bo = new ByteArrayOutputStream(len > 0 ? (int) len : 65536);
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bo.write(buf, 0, n);
                    if (bo.size() > MAX_DOWNLOAD) return null;
                }
            }
            return bo.toByteArray();
        } finally {
            c.disconnect();
        }
    }

    private static String hash(String s) throws Exception {
        byte[] d = MessageDigest.getInstance("MD5").digest(s.getBytes("UTF-8"));
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
