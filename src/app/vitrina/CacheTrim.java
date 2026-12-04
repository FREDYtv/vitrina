package app.vitrina;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Учёт и очистка дискового кеша картинок: файлы *.w, лимит в байтах, удаляем самые давние. */
final class CacheTrim {
    private CacheTrim() { }

    static long size(File dir) {
        long n = 0;
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) if (f.getName().endsWith(".w")) n += f.length();
        return n;
    }

    /** Сносит файлы старого формата и зависшие .tmp; при превышении лимита освобождает место до 80% лимита. */
    static synchronized void trim(File dir, long limit) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        long now = System.currentTimeMillis(), total = 0;
        List<File> keep = new ArrayList<>();
        for (File f : fs) {
            String n = f.getName();
            if (n.endsWith(".w")) { keep.add(f); total += f.length(); }
            else if (n.endsWith(".tmp")) { if (now - f.lastModified() > 3600_000L) f.delete(); }
            else f.delete();
        }
        if (total <= limit) return;
        Collections.sort(keep, new Comparator<File>() {
            @Override public int compare(File a, File b) { return Long.compare(a.lastModified(), b.lastModified()); }
        });
        long goal = (long) (limit * 0.8);
        for (File f : keep) {
            if (total <= goal) break;
            total -= f.length();
            f.delete();
        }
    }
}
