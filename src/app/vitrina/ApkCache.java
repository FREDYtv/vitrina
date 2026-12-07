package app.vitrina;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Кеш скачанных APK. После установки файлы не удаляются сразу, а лежат столько часов, сколько выбрано
 * в настройках. Если нужная версия уже есть в кеше (совпали контрольные суммы файлов каталога),
 * она не скачивается повторно.
 */
final class ApkCache {
    private static final String SIG = "sig.tmp";    // «.tmp» — чтобы отметку не приняли за APK

    private ApkCache() { }

    static File root(Context c) { return new File(c.getCacheDir(), "apkcache"); }

    private static String sig(List<Models.Link> links) {
        StringBuilder sb = new StringBuilder();
        for (Models.Link l : links) sb.append(l.hash).append(':').append(l.size).append(';');
        return sb.toString();
    }

    /** Запоминает, какой версии соответствуют файлы в папке загрузки. */
    static void stamp(File dir, List<Models.Link> links) {
        try (FileOutputStream o = new FileOutputStream(new File(dir, SIG))) {
            o.write(sig(links).getBytes("UTF-8"));
        } catch (Throwable ignored) { }
    }

    /** Скачанные файлы той же версии уже лежат в рабочей папке (например, после неудачной установки). */
    private static List<File> inPlace(Context c, String pkg, List<Models.Link> links) {
        File w = Installer.workDir(c, pkg), s = new File(w, SIG);
        if (!s.isFile()) return null;
        try {
            byte[] b = new byte[(int) Math.min(s.length(), 65536)];
            try (java.io.FileInputStream in = new java.io.FileInputStream(s)) { int n = in.read(b); if (n < 0) n = 0; b = java.util.Arrays.copyOf(b, n); }
            if (!new String(b, "UTF-8").equals(sig(links))) return null;
            List<File> files = new ArrayList<>();
            File[] fs = w.listFiles();
            if (fs != null) for (File f : fs) if (f.isFile() && !f.getName().endsWith(".tmp") && f.length() > 0) files.add(f);
            return files.isEmpty() ? null : files;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Возвращает готовые файлы (из рабочей папки или из кеша) либо null, если подходящих нет. */
    static List<File> restore(Context c, String pkg, List<Models.Link> links) {
        List<File> here = inPlace(c, pkg, links);
        if (here != null) return here;
        long keepMs = Prefs.apkKeepHours() * 3600L * 1000;
        if (keepMs <= 0) return null;
        File d = new File(root(c), pkg), s = new File(d, SIG);
        if (!s.isFile()) return null;
        try {
            byte[] b = new byte[(int) Math.min(s.length(), 65536)];
            try (java.io.FileInputStream in = new java.io.FileInputStream(s)) { int n = in.read(b); if (n < 0) n = 0; b = java.util.Arrays.copyOf(b, n); }
            boolean same = new String(b, "UTF-8").equals(sig(links));
            boolean fresh = System.currentTimeMillis() - s.lastModified() <= keepMs;
            if (!same || !fresh) { Installer.deleteRec(d); return null; }
            List<File> files = new ArrayList<>();
            File[] fs = d.listFiles();
            if (fs != null) for (File f : fs) if (f.isFile() && !f.getName().endsWith(".tmp") && f.length() > 0) files.add(f);
            if (files.isEmpty()) { Installer.deleteRec(d); return null; }
            File w = Installer.workDir(c, pkg);
            Installer.deleteRec(w);
            w.getParentFile().mkdirs();
            if (!d.renameTo(w)) return null;
            List<File> out = new ArrayList<>();
            for (File f : files) out.add(new File(w, f.getName()));
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** После успешной установки: оставляем файлы в кеше на выбранное время или удаляем сразу. */
    static void keepOrDelete(Context c, String pkg) {
        File w = Installer.workDir(c, pkg);
        File s = new File(w, SIG);
        if (Prefs.apkKeepHours() > 0 && s.isFile()) {
            File d = new File(root(c), pkg);
            Installer.deleteRec(d);
            root(c).mkdirs();
            s.setLastModified(System.currentTimeMillis());
            if (!w.renameTo(d)) Installer.deleteRec(w);
            trim(c);
        } else {
            Installer.deleteRec(w);
        }
    }

    /** Удаляет из кеша всё, что лежит дольше выбранного срока. */
    static void trim(Context c) {
        File[] ds = root(c).listFiles();
        if (ds == null) return;
        long keepMs = Prefs.apkKeepHours() * 3600L * 1000;
        long now = System.currentTimeMillis();
        for (File d : ds) {
            File s = new File(d, SIG);
            long t = s.isFile() ? s.lastModified() : d.lastModified();
            if (keepMs <= 0 || now - t > keepMs) Installer.deleteRec(d);
        }
        enforceCap(c);
    }

    /** Общий размер кеша не больше этого значения: самые старые версии удаляются первыми. */
    static long maxBytes = 1_000_000_000L;

    private static void enforceCap(Context c) {
        File[] ds = root(c).listFiles();
        if (ds == null) return;
        java.util.Arrays.sort(ds, new java.util.Comparator<File>() {
            @Override public int compare(File a, File b) { return Long.compare(stamp(a), stamp(b)); }
        });
        long total = 0;
        for (File d : ds) total += dirSize(d);
        for (File d : ds) {
            if (total <= maxBytes) break;
            total -= dirSize(d);
            Installer.deleteRec(d);
        }
    }

    private static long stamp(File d) {
        File s = new File(d, SIG);
        return s.isFile() ? s.lastModified() : d.lastModified();
    }

    static long size(Context c) {
        long n = 0;
        File[] ds = root(c).listFiles();
        if (ds != null) for (File d : ds) n += dirSize(d);
        return n;
    }

    private static long dirSize(File f) {
        if (f.isFile()) return f.length();
        long n = 0;
        File[] ch = f.listFiles();
        if (ch != null) for (File x : ch) n += dirSize(x);
        return n;
    }

    static void clear(Context c) { Installer.deleteRec(root(c)); }
}
