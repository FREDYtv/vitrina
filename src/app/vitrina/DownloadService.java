package app.vitrina;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Скачивает пакеты по очереди, распаковывает zip → apk и отдаёт установщику. */
public class DownloadService extends Service {
    private static final int NOTIF_ID = 1001;
    private final ExecutorService queue = Executors.newFixedThreadPool(Prefs.dlParallel());
    private final AtomicInteger pending = new AtomicInteger();
    private NotificationManager nm;
    private long lastNotif;
    private final java.util.Map<String, Long> lastUiAt = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.Map<String, Integer> activePct = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.Map<String, String> activeLabel = new java.util.concurrent.ConcurrentHashMap<>();

    static class Cancelled extends RuntimeException { }

    static class BadHash extends IOException {
        BadHash(String m) { super(m); }
    }

    static void start(Context c, Models.Info info) { start(c, info, false); }

    /** Скачать и сохранить файл в «Загрузки», не устанавливая (Android 10+). */
    static void save(Context c, Models.Info info) { start(c, info, true); }

    private static void start(Context c, Models.Info info, boolean save) {
        if (save && Build.VERSION.SDK_INT < 29) {
            Installs.set(info.pkg, new Installs.St(Installs.FAILED, "Сохранение в «Загрузки» доступно на Android 10 и новее"));
            return;
        }
        if (Prefs.wifiOnly() && Util.isMetered(c)) {
            Installs.set(info.pkg, new Installs.St(Installs.FAILED,
                    "Включена загрузка только по Wi‑Fi, а сейчас мобильная сеть. Подключитесь к Wi‑Fi или отключите ограничение в настройках."));
            return;
        }
        // после ошибки (и после перезапуска приложения, если на диске остались недокачанные части) докачиваем, а не начинаем с нуля
        final boolean resume = Installs.get(info.pkg).kind == Installs.FAILED || hasPartial(c, info.pkg);
        Installs.clearCancel(info.pkg);     // сбрасываем старую отмену именно здесь: отмена после этого уже не теряется
        Installs.set(info.pkg, new Installs.St(Installs.PREPARING));
        icons.put(info.pkg, info.icon == null ? "" : info.icon);
        Intent i = new Intent(c, DownloadService.class)
                .putExtra("pkg", info.pkg).putExtra("appId", info.appId).putExtra("label", info.name)
                .putExtra("resume", resume).putExtra("save", save).putExtra("ver", info.versionName.isEmpty() ? String.valueOf(info.versionCode) : info.versionName);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (RuntimeException e) {
            Installs.set(info.pkg, new Installs.St(Installs.FAILED, "Система не разрешила запуск загрузки в фоне"));
        }
    }

    /** Ссылка на значок приложения по пакету: понадобится при сохранении файла в «Загрузки». */
    private static final java.util.Map<String, String> icons = new java.util.concurrent.ConcurrentHashMap<>();

    /** Активные соединения по пакету: кнопка «Отмена» разрывает их, чтобы не ждать таймаута чтения. */
    private static final java.util.Map<String, java.util.List<HttpURLConnection>> conns = new java.util.concurrent.ConcurrentHashMap<>();

    static synchronized void track(String pkg, HttpURLConnection c) {
        java.util.List<HttpURLConnection> l = conns.get(pkg);
        if (l == null) { l = new java.util.concurrent.CopyOnWriteArrayList<>(); conns.put(pkg, l); }
        l.add(c);
    }

    /** Прерывает текущие соединения загрузки этого пакета (вызывается из Installs.cancel). */
    static void abort(String pkg) {
        java.util.List<HttpURLConnection> l = conns.get(pkg);
        if (l != null) for (HttpURLConnection c : l) { try { c.disconnect(); } catch (Throwable ignored) { } }
    }

    private static boolean isPartName(String name) { return name.matches("part\\d+\\.zip") || ParallelDl.isTempName(name); }

    private static boolean hasPartial(Context c, String pkg) {
        File[] fs = Installer.workDir(c, pkg).listFiles();
        if (fs != null) for (File f : fs) if (isPartName(f.getName()) && f.length() > 0) return true;
        return false;
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        nm = Installer.nm(this);
        Installer.ensureChannels(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || intent.getStringExtra("pkg") == null) { stopSelf(); return START_NOT_STICKY; }
        final String pkg = intent.getStringExtra("pkg");
        final long appId = intent.getLongExtra("appId", 0);
        final String label = intent.getStringExtra("label") == null ? pkg : intent.getStringExtra("label");
        final boolean saveOnly = intent.getBooleanExtra("save", false);
        final boolean resumeDl = intent.getBooleanExtra("resume", false);
        final String ver = intent.getStringExtra("ver") == null ? "" : intent.getStringExtra("ver");
        goForeground(notification(label, -1, pending.incrementAndGet() - 1));
        queue.execute(new Runnable() {
            @Override public void run() {
                android.os.PowerManager.WakeLock wl = null;
                android.net.wifi.WifiManager.WifiLock wf = null;
                try {
                    // Не даём процессору и Wi‑Fi «засыпать» при выключенном экране, пока идёт загрузка (с потолком времени)
                    android.os.PowerManager pm = (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
                    wl = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "vitrina:download");
                    wl.setReferenceCounted(false);
                    wl.acquire(60 * 60 * 1000L);
                    android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                    if (wm != null) {
                        wf = wm.createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "vitrina:download");
                        wf.setReferenceCounted(false);
                        wf.acquire();
                    }
                } catch (Throwable ignored) { }
                try {
                    workWithRetry(pkg, appId, label, saveOnly, ver, resumeDl);
                } catch (Cancelled c) {
                    Installer.deleteRec(Installer.workDir(DownloadService.this, pkg));
                    Installs.set(pkg, new Installs.St(Installs.IDLE));
                } catch (BadHash h) {
                    Installer.deleteRec(Installer.workDir(DownloadService.this, pkg));
                    Installs.set(pkg, new Installs.St(Installs.FAILED, h.getMessage()));
                } catch (Throwable t) {
                    if (Installs.isCancelled(pkg)) {
                        // соединение оборвано кнопкой «Отмена» — это не ошибка
                        Installer.deleteRec(Installer.workDir(DownloadService.this, pkg));
                        Installs.set(pkg, new Installs.St(Installs.IDLE));
                    } else {
                        // Частично скачанные части оставляем: следующая попытка продолжит с места остановки
                        boolean partial = false;
                        File[] fs = Installer.workDir(DownloadService.this, pkg).listFiles();
                        if (fs != null) for (File f : fs) if (isPartName(f.getName()) && f.length() > 0) partial = true;
                        Installs.set(pkg, new Installs.St(Installs.FAILED, Http.friendly(t)
                                + (partial ? " Повторите — загрузка продолжится с места остановки." : "")));
                    }
                } finally {
                    try { if (wl != null && wl.isHeld()) wl.release(); } catch (Throwable ignored) { }
                    try { if (wf != null && wf.isHeld()) wf.release(); } catch (Throwable ignored) { }
                    conns.remove(pkg);
                    Installs.clearCancel(pkg);
                    activePct.remove(pkg); activeLabel.remove(pkg); lastUiAt.remove(pkg);
                    if (pending.get() > 1) refreshNotification(true);
                    if (pending.decrementAndGet() <= 0) {
                        // проверяем ещё раз в главном потоке: новая загрузка могла прийти за миг до этого
                        App.main.post(new Runnable() {
                            @Override public void run() {
                                if (pending.get() <= 0) { stopForeground(true); stopSelf(); }
                            }
                        });
                    }
                }
            }
        });
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() { queue.shutdown(); super.onDestroy(); }

    /** При обрыве сети или зависании пробуем ещё до двух раз, продолжая с места остановки. */
    private void workWithRetry(String pkg, long appId, String label, boolean saveOnly, String ver, boolean resume) throws Exception {
        int attempt = 0;
        while (true) {
            try {
                work(pkg, appId, label, saveOnly, ver, resume);
                return;
            } catch (BadHash h) {
                throw h;
            } catch (IOException e) {
                if (++attempt >= 3 || Installs.isCancelled(pkg) || !retryable(e)) throw e;
                Installs.set(pkg, new Installs.St(Installs.PREPARING, "Связь прервалась, повторяем (" + (attempt + 1) + " из 3)…"));
                try { Thread.sleep(2000L * attempt); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); throw e; }
                check(pkg);
                resume = true;
            }
        }
    }

    /** Повторяем только то, что может пройти со временем: сеть, таймауты, 5xx. Постоянные ошибки (4xx, нет места, битый архив) — сразу наружу. */
    private static boolean retryable(IOException e) {
        if (e instanceof Http.HttpError) {
            int code = ((Http.HttpError) e).code;
            return code >= 500 || code == 408 || code == 429;
        }
        String m = e.getMessage();
        if (m == null) return true;
        return !m.contains("Не хватает места") && !m.contains("В архиве нет APK") && !m.contains("RuStore не отдал ссылку");
    }

    private void work(String pkg, long appId, String label, boolean saveOnly, String ver, boolean resume) throws Exception {
        try {
            doWork(pkg, appId, label, saveOnly, ver, resume);
        } catch (BadHash h) {
            Installer.deleteRec(Installer.workDir(this, pkg));
            if (!resume) throw h;
            doWork(pkg, appId, label, saveOnly, ver, false);   // докачка дала битый файл — тихо качаем заново целиком
        }
    }

    private void doWork(String pkg, long appId, String label, boolean saveOnly, String ver, boolean resume) throws Exception {
        // обновление уже установленного приложения берём для типа этого устройства
        if (Util.installedVersion(this, pkg) >= 0) Http.forcedTv.set(Prefs.isTv()); else Http.forcedTv.remove();
        Installs.set(pkg, new Installs.St(Installs.PREPARING));
        List<Models.Link> links = Api.downloadLinks(appId, Util.installedVersion(this, pkg) < 0);
        check(pkg);

        File dir = Installer.workDir(this, pkg);
        List<File> apks = ApkCache.restore(this, pkg, links);   // эта версия уже скачана и лежит в кеше
        if (apks != null) {
            Installs.set(pkg, new Installs.St(Installs.PREPARING, "Файл найден в кеше"));
        } else {
            apks = fetch(pkg, label, links, resume);
            ApkCache.stamp(dir, links);
        }
        check(pkg);

        if (saveOnly) {
            List<String> savedNames = new ArrayList<>();       // под какими именами файлы реально сохранены
            String where = saveToDownloads(apks, label, ver, savedNames);
            Prefs.rememberSaved(savedNames, pkg, icons.get(pkg), label);
            Installer.deleteRec(Installer.workDir(this, pkg));   // файлы уже в «Загрузках» — вторая копия в кеше не нужна
            Installs.set(pkg, new Installs.St(Installs.SAVED, where));
            Installer.notifyAction(this, pkg, label, "Сохранено: " + where,
                    new Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        if (Prefs.autoInstall()) {
            Installer.commit(this, pkg, label, apks);
        } else {
            Installs.putReady(pkg, apks);
            Installs.set(pkg, new Installs.St(Installs.READY));
            Installer.notifyAction(this, pkg, label, "Скачано. Нажмите, чтобы установить", Installer.openAppIntent(this, pkg));
        }
    }

    /** Скачивает и проверяет все части; возвращает готовые к установке APK. */
    private List<File> fetch(String pkg, String label, List<Models.Link> links, boolean resume) throws Exception {
        long total = 0;
        for (Models.Link l : links) total += l.size;
        if (!resume && total > 0) {
            long free = getCacheDir().getUsableSpace();
            long need = total + total / 4 + (32L << 20);
            if (free > 0 && free < need) {
                throw new IOException("Не хватает места: нужно около " + Util.size(need) + ", свободно " + Util.size(free) + ". Освободите память и повторите");
            }
        }
        File dir = Installer.workDir(this, pkg);
        if (!resume) {
            Installer.deleteRec(dir);
        } else {
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) if (!isPartName(f.getName())) f.delete();
        }
        dir.mkdirs();

        List<File> parts = new ArrayList<>();
        long completed = 0;
        for (int i = 0; i < links.size(); i++) {
            File zip = new File(dir, "part" + i + ".zip");
            long len = downloadTo(links.get(i).url, zip, pkg, label, completed, total, links.get(i).size, resume);
            Installs.set(pkg, new Installs.St(Installs.PREPARING, "Проверка файла…"));
            if (!Hash.verify(zip, links.get(i).hash)) {
                throw new BadHash("Контрольная сумма не совпала: файл повреждён или подменён. Попробуйте ещё раз.");
            }
            completed += len;
            parts.add(zip);
        }
        check(pkg);
        List<File> apks = new ArrayList<>();
        for (File z : parts) apks.addAll(unwrap(z, dir));
        check(pkg);
        return apks;
    }

    /**
     * Копирует APK прямо в «Загрузки» через MediaStore, без вложенной папки. Одно приложение — один .apk;
     * приложение из нескольких частей (splits) упаковывается в .apks или, по настройке, сохраняется отдельными .apk.
     */
    private String saveToDownloads(List<File> all, String label, String ver, List<String> names) throws IOException {
        // В архиве RuStore бывает готовый универсальный APK («UNIVERSAL_APK_…»): как раз его отдают другие клиенты.
        // Если он есть, сохраняем только его, одним файлом .apk, а не весь набор частей.
        List<File> apks = all;
        if (all.size() > 1) {
            for (File f : all) {
                if (f.getName().toLowerCase().contains("universal")) { apks = new ArrayList<>(); apks.add(f); break; }
            }
        }
        String base = label.replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
        if (base.length() > 60) base = base.substring(0, 60);
        String v = ver.replaceAll("[^0-9A-Za-z._-]", "");
        String stem = base + (v.isEmpty() ? "" : "_" + v);
        String apkMime = "application/vnd.android.package-archive";
        if (apks.size() == 1) {
            return "Загрузки/" + insertDownload(stem + ".apk", apkMime, apks.get(0), names);
        }
        if (Prefs.splitSave() == 1) {
            String first = null;
            for (int i = 0; i < apks.size(); i++) {
                String n = insertDownload(stem + "_part" + (i + 1) + ".apk", apkMime, apks.get(i), names);
                if (first == null) first = n;
            }
            return "Загрузки/" + first + " и ещё " + (apks.size() - 1);
        }
        File tmp = new File(getCacheDir(), "bundle.tmp");
        String savedName;
        try {
            try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(new FileOutputStream(tmp))) {
                z.setLevel(java.util.zip.Deflater.NO_COMPRESSION);
                for (File f : apks) {
                    z.putNextEntry(new ZipEntry(f.getName()));
                    try (InputStream in = new java.io.FileInputStream(f)) {
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = in.read(buf)) > 0) z.write(buf, 0, n);
                    }
                    z.closeEntry();
                }
            }
            savedName = insertDownload(stem + ".apks", "application/octet-stream", tmp, names);
        } finally {
            tmp.delete();
        }
        return "Загрузки/" + savedName;
    }

    /**
     * Создаёт файл в «Загрузках» и записывает в него src. Если такое имя уже занято (файл лежит там с прошлого раза
     * или от другого приложения), система отвечает «UNIQUE constraint failed: files._data» — тогда берём имя с номером.
     * Возвращает имя, под которым файл реально сохранён.
     */
    private String insertDownload(String name, String mime, File src, List<String> names) throws IOException {
        android.content.ContentResolver r = getContentResolver();
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        RuntimeException last = null;
        for (int i = 0; i < 30; i++) {
            String candidate = i == 0 ? name : stem + " (" + i + ")" + ext;
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, candidate);
            cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime);
            cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS);
            android.net.Uri u;
            try {
                u = r.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            } catch (RuntimeException e) {
                String m = String.valueOf(e.getMessage()).toLowerCase();
                if (m.contains("unique") || m.contains("constraint") || m.contains("exist")) { last = e; continue; }
                throw e;
            }
            if (u == null) continue;                       // на некоторых прошивках при занятом имени вместо ошибки приходит null
            try (InputStream in = new java.io.FileInputStream(src); java.io.OutputStream out = r.openOutputStream(u)) {
                byte[] buf = new byte[131072];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            } catch (IOException | RuntimeException e) {
                try { r.delete(u, null, null); } catch (Throwable ignored) { }   // не оставляем пустой огрызок файла
                throw e;
            }
            names.add(candidate);
            return candidate;
        }
        throw new IOException("Не удалось создать файл в «Загрузках»" + (last != null ? ": " + last.getMessage() : ""));
    }

    /**
     * Прогресс загрузки: экран обновляем не чаще раза в 120 мс на приложение, уведомление — раз в 700 мс на все.
     * Когда качается несколько приложений, в уведомлении общий итог.
     */
    private void report(String pkg, String label, long before, long done, long total) {
        long now = System.currentTimeMillis();
        Long last = lastUiAt.get(pkg);
        if (last == null || now - last > 120) {
            lastUiAt.put(pkg, now);
            Installs.set(pkg, new Installs.St(Installs.DOWNLOADING, before + done, total));
        }
        int pct = total > 0 ? (int) Math.min(100, (before + done) * 100 / total) : -1;
        activePct.put(pkg, pct);
        activeLabel.put(pkg, label);
        refreshNotification(false);
    }

    private synchronized void refreshNotification(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - lastNotif < 700) return;
        lastNotif = now;
        int n = activePct.size();
        if (n == 0) return;
        int queued = Math.max(0, pending.get() - n);
        String label;
        int pct;
        if (n == 1) {
            String k = activePct.keySet().iterator().next();
            label = activeLabel.get(k);
            pct = activePct.get(k);
        } else {
            long sum = 0; int known = 0;
            for (int v : activePct.values()) if (v >= 0) { sum += v; known++; }
            pct = known > 0 ? (int) (sum / known) : -1;
            label = "Загрузка приложений: " + n;
        }
        try { nm.notify(NOTIF_ID, notification(label == null ? "Витрина" : label, pct, queued)); } catch (Throwable ignored) { }
    }

    private void check(String pkg) { if (Installs.isCancelled(pkg)) throw new Cancelled(); }

    private long downloadTo(String url, File target, String pkg, String label, long before, long total, long expected, boolean resume) throws IOException {
        long have = resume && target.exists() ? target.length() : 0;
        if (expected > 0 && have > expected) { target.delete(); have = 0; }
        if (expected > 0 && have == expected) {                      // эта часть уже докачана
            Installs.set(pkg, new Installs.St(Installs.DOWNLOADING, before + have, total));
            return have;
        }
        if (have > 0) ParallelDl.cleanTemp(target);      // докачиваем одним потоком — куски от параллельной загрузки больше не нужны
        int threads = Prefs.dlThreads();
        if (have == 0 && threads > 1 && expected >= 2 * ParallelDl.MIN_SEG) {
            final long beforeF = before, totalF = total;
            try {
                ParallelDl.download(url, target, expected, threads, new ParallelDl.Sink() {
                    @Override public void prepare(HttpURLConnection conn) { Http.cdnHeaders(conn); track(pkg, conn); }
                    @Override public void progress(long done) { report(pkg, label, beforeF, done, totalF); }
                    @Override public boolean cancelled() { return Installs.isCancelled(pkg); }
                });
                Installs.set(pkg, new Installs.St(Installs.DOWNLOADING, before + expected, total));
                return expected;
            } catch (ParallelDl.NoRange e) {
                // сервер не умеет отдавать файл частями — качаем одним потоком, как раньше
            } catch (ParallelDl.Stop e) {
                throw new Cancelled();
            }
        }
        HttpURLConnection c = Http.open(url);
        track(pkg, c);
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        Http.cdnHeaders(c);
        if (have > 0) c.setRequestProperty("Range", "bytes=" + have + "-");
        try {
            int code = c.getResponseCode();
            if (code == 416 && have > 0) {                           // сервер не принял докачку — начинаем часть заново
                c.disconnect();
                target.delete();
                return downloadTo(url, target, pkg, label, before, total, expected, false);
            }
            boolean append = have > 0 && code == 206;
            if (code != 200 && !append) throw new IOException("Сервер файлов ответил HTTP " + code);
            if (!append) have = 0;
            long len = Http.contentLength(c);
            if (total <= 0 && len > 0) total = len + have;
            long written = have;
            try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(target, append)) {
                byte[] buf = new byte[131072];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    written += n;
                    if (Installs.isCancelled(pkg)) throw new Cancelled();
                    report(pkg, label, before, written, total);
                }
            }
            Installs.set(pkg, new Installs.St(Installs.DOWNLOADING, before + written, total));
            return written;
        } finally {
            c.disconnect();
        }
    }

    /**
     * RuStore отдаёт zip: внутри APK и baseline-профили; у app bundle — по архиву на каждый split.
     * Если архив сам является APK (есть AndroidManifest.xml), берём его как есть.
     */
    private List<File> unwrap(File archive, File dir) throws IOException {
        List<File> out = new ArrayList<>();
        try (ZipFile z = new ZipFile(archive)) {
            if (z.getEntry("AndroidManifest.xml") != null) { out.add(archive); return out; }
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory() || !e.getName().toLowerCase().endsWith(".apk")) continue;
                String name = e.getName();
                name = name.substring(name.lastIndexOf('/') + 1);
                File f = new File(dir, archive.getName().replace(".zip", "") + "-" + name);
                try (InputStream in = z.getInputStream(e); FileOutputStream os = new FileOutputStream(f)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                }
                out.add(f);
            }
        }
        if (out.isEmpty()) throw new IOException("В архиве нет APK");
        archive.delete();
        return out;
    }

    private void goForeground(Notification n) {
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(NOTIF_ID, n);
    }

    private Notification notification(String label, int pct, int queued) {
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT | UI.piImmutable());
        String text = pct >= 0 ? "Загрузка: " + pct + "%" : "Подготовка…";
        if (queued > 0) text += "  ·  в очереди: " + queued;
        return Installer.color(Installer.builder(this, Installer.CH_DL).setSmallIcon(R.drawable.ic_notify), 0xFF0A6EFF)
                .setLargeIcon(Installer.largeIcon(this))
                .setContentTitle(label).setContentText(text)
                .setOngoing(true).setOnlyAlertOnce(true)
                .setProgress(100, Math.max(pct, 0), pct < 0)
                .setContentIntent(pi).build();
    }
}
