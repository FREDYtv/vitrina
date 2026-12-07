package app.vitrina;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Скачивание одного файла несколькими параллельными соединениями (HTTP Range). Один поток к CDN часто упирается
 * в ограничение скорости на соединение, несколько потоков его обходят. Каждый поток пишет свой кусок в отдельный
 * временный файл, длина которого и есть прогресс: после обрыва докачка продолжается с того же места.
 * Если сервер не умеет Range или размер не совпал, бросается {@link NoRange}: вызывающий качает одним потоком.
 */
final class ParallelDl {
    private ParallelDl() { }

    interface Sink {
        /** Заголовки запроса (User-Agent и т. п.). */
        void prepare(HttpURLConnection c);
        /** Сколько байт файла уже на диске (вызывается из разных потоков). */
        void progress(long done);
        boolean cancelled();
    }

    /** Сервер не поддерживает скачивание частями: качать одним потоком. */
    static class NoRange extends IOException { NoRange(String m) { super(m); } }

    /** Пользователь отменил загрузку. */
    static class Stop extends RuntimeException { }

    static final long MIN_SEG = 2L << 20;

    /** Имена временных файлов: «partN.zip.s&lt;потоков&gt;_&lt;номер&gt;.tmp» и «partN.zip.asm.tmp». */
    static boolean isTempName(String name) {
        return name.matches("part\\d+\\.zip\\.s\\d+_\\d+\\.tmp|part\\d+\\.zip\\.asm\\.tmp");
    }

    static void download(final String url, File target, final long expected, int threads, final Sink rawSink) throws IOException {
        final int n = (int) Math.max(1, Math.min(threads, expected / MIN_SEG));
        final long segLen = (expected + n - 1) / n;
        final File[] segs = new File[n];
        final long[] start = new long[n], want = new long[n];
        final AtomicLong done = new AtomicLong();
        final Object lock = new Object();
        final long[] reported = {0};
        final Sink sink = new Sink() {      // прогресс из разных потоков доставляем по возрастанию, чтобы полоса не «дёргалась» назад
            @Override public void prepare(HttpURLConnection c) { rawSink.prepare(c); }
            @Override public void progress(long v) { synchronized (lock) { if (v > reported[0]) { reported[0] = v; rawSink.progress(v); } } }
            @Override public boolean cancelled() { return rawSink.cancelled(); }
        };

        // Куски от прошлой попытки с другим числом потоков не подходят: у них другие границы
        File dir = target.getParentFile();
        String prefix = target.getName() + ".s";
        File[] old = dir == null ? null : dir.listFiles();
        if (old != null) for (File f : old) {
            String nm = f.getName();
            if (nm.startsWith(prefix) && nm.endsWith(".tmp") && !nm.startsWith(prefix + n + "_")) f.delete();
        }
        for (int i = 0; i < n; i++) {
            start[i] = i * segLen;
            want[i] = Math.min(expected, start[i] + segLen) - start[i];
            segs[i] = new File(target.getPath() + ".s" + n + "_" + i + ".tmp");
            long have = segs[i].isFile() ? segs[i].length() : 0;
            if (have > want[i]) { segs[i].delete(); have = 0; }
            done.addAndGet(have);
        }
        sink.progress(done.get());

        final AtomicBoolean abort = new AtomicBoolean();
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        final List<HttpURLConnection> open = new ArrayList<>();
        ExecutorService ex = Executors.newFixedThreadPool(n);
        try {
            List<Future<Void>> fs = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                final int idx = i;
                fs.add(ex.submit(new Callable<Void>() {
                    @Override public Void call() {
                        try {
                            fetchSeg(url, segs[idx], start[idx], want[idx], expected, sink, done, abort, open);
                        } catch (Throwable t) {
                            if (failure.compareAndSet(null, t)) {
                                abort.set(true);
                                disconnectAll(open);
                            }
                        }
                        return null;
                    }
                }));
            }
            for (Future<Void> f : fs) {
                try { f.get(); }
                catch (Exception e) {
                    abort.set(true);
                    disconnectAll(open);
                    if (e instanceof InterruptedException) Thread.currentThread().interrupt();
                    failure.compareAndSet(null, e);
                }
            }
        } finally {
            ex.shutdownNow();
        }

        Throwable t = failure.get();
        if (t != null) {
            if (t instanceof NoRange) { for (File s : segs) s.delete(); throw (NoRange) t; }
            if (t instanceof Stop) throw (Stop) t;
            if (t instanceof IOException) throw (IOException) t;
            if (t instanceof RuntimeException) throw (RuntimeException) t;
            throw new IOException(t.getMessage() == null ? "Не удалось скачать файл" : t.getMessage());
        }

        // Сборка без удвоения места на диске: первый кусок становится файлом, остальные дописываем по порядку и сразу удаляем
        for (int i = 0; i < n; i++) if (segs[i].length() != want[i]) throw new IOException("Часть файла скачалась не полностью");
        target.delete();
        if (segs[0].renameTo(target)) {
            try (FileOutputStream out = new FileOutputStream(target, true)) {
                byte[] buf = new byte[131072];
                for (int i = 1; i < n; i++) {
                    try (InputStream in = new FileInputStream(segs[i])) {
                        int r;
                        while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                    }
                    segs[i].delete();
                }
            }
            if (target.length() != expected) { target.delete(); throw new IOException("Размер собранного файла не совпал"); }
            return;
        }
        // не удалось переименовать — собираем копированием
        File asm = new File(target.getPath() + ".asm.tmp");
        try (FileOutputStream out = new FileOutputStream(asm)) {
            byte[] buf = new byte[131072];
            for (int i = 0; i < n; i++) {
                try (InputStream in = new FileInputStream(segs[i])) {
                    int r;
                    while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                }
            }
        } catch (IOException e) {
            asm.delete();
            throw e;
        }
        if (asm.length() != expected) { asm.delete(); throw new IOException("Размер собранного файла не совпал"); }
        if (!asm.renameTo(target)) { asm.delete(); throw new IOException("Не удалось сохранить файл"); }
        for (File s2 : segs) s2.delete();
    }

    /** Убирает временные куски этого файла (например, когда его решили докачивать одним потоком). */
    static void cleanTemp(File target) {
        File dir = target.getParentFile();
        File[] fs = dir == null ? null : dir.listFiles();
        if (fs == null) return;
        String prefix = target.getName() + ".";
        for (File f : fs) if (f.getName().startsWith(prefix) && isTempName(f.getName())) f.delete();
    }

    private static void disconnectAll(List<HttpURLConnection> open) {
        synchronized (open) { for (HttpURLConnection c : open) { try { c.disconnect(); } catch (Throwable ignored) { } } }
    }

    private static void fetchSeg(String url, File seg, long start, long want, long expected, Sink sink, AtomicLong done,
                                 AtomicBoolean abort, List<HttpURLConnection> open) throws IOException {
        long have = seg.isFile() ? seg.length() : 0;
        if (have >= want) return;
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        synchronized (open) { open.add(c); }
        try {
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            sink.prepare(c);
            c.setRequestProperty("Range", "bytes=" + (start + have) + "-" + (start + want - 1));
            int code = c.getResponseCode();
            if (code != 206) throw new NoRange("Сервер ответил HTTP " + code + " на запрос части файла");
            String cr = c.getHeaderField("Content-Range");            // bytes 0-99/1000
            if (cr != null) {
                int s = cr.lastIndexOf('/');
                if (s > 0) {
                    try {
                        if (Long.parseLong(cr.substring(s + 1).trim()) != expected) throw new NoRange("Размер файла на сервере не совпал");
                    } catch (NumberFormatException ignored) { }
                }
            }
            try (InputStream in = c.getInputStream(); FileOutputStream os = new FileOutputStream(seg, true)) {
                byte[] buf = new byte[65536];
                long got = have;
                int r;
                while (got < want && (r = in.read(buf, 0, (int) Math.min(buf.length, want - got))) > 0) {
                    os.write(buf, 0, r);
                    got += r;
                    sink.progress(done.addAndGet(r));
                    if (abort.get() || sink.cancelled()) throw new Stop();
                }
                if (got < want) throw new IOException("Соединение оборвалось");
            }
        } finally {
            c.disconnect();
            synchronized (open) { open.remove(c); }
        }
    }
}
