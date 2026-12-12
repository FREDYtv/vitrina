package app.vitrina;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public class Installer {
    static final String CH_DL = "downloads", CH_INST = "install", CH_DONE = "installed", CH_UPD = "updates";

    static void ensureChannels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH_DL, "Загрузки", NotificationManager.IMPORTANCE_LOW));
        nm.createNotificationChannel(new NotificationChannel(CH_INST, "Установка", NotificationManager.IMPORTANCE_DEFAULT));
        nm.createNotificationChannel(new NotificationChannel(CH_DONE, "Установлено", NotificationManager.IMPORTANCE_DEFAULT));
        nm.createNotificationChannel(new NotificationChannel(CH_UPD, "Обновления приложений", NotificationManager.IMPORTANCE_DEFAULT));
    }

    static File workDir(Context c, String pkg) { return new File(c.getCacheDir(), "packages/" + pkg); }

    /** Удаляет скачанные, но так и не установленные пакеты старше трёх суток. */
    static void cleanOldPackages(final Context c) {
        App.io.execute(new Runnable() {
            @Override public void run() {
                int keep = Prefs.apkKeepHours();
                long age = keep > 0 ? keep * 3600L * 1000 : 3L * 24 * 3600 * 1000;
                File[] dirs = new File(c.getCacheDir(), "packages").listFiles();
                long limit = System.currentTimeMillis() - age;
                if (dirs != null) for (File d : dirs) {
                    if (d.lastModified() >= limit) continue;
                    // каталог не обновляет время при росте файла внутри: идущую загрузку не трогаем
                    if (Installs.get(d.getName()).busy()) continue;
                    deleteRec(d);
                }
                ApkCache.trim(c);
            }
        });
    }

    private static android.graphics.Bitmap largeIcon;

    /** Полноцветная иконка Витрины для уведомлений (маленький значок система рисует одним цветом). */
    static android.graphics.Bitmap largeIcon(Context c) {
        if (largeIcon == null) {
            try {
                // рисуем саму иконку приложения (адаптивную), ту же, что в лаунчере
                android.graphics.drawable.Drawable ic = c.getDrawable(R.mipmap.ic_launcher);
                android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888);
                ic.setBounds(0, 0, 192, 192);
                ic.draw(new android.graphics.Canvas(b));
                largeIcon = b;
            } catch (Throwable ignored) { }
        }
        return largeIcon;
    }

    /**
     * Если пользователь закрыл системный диалог установки, а «Витрина» об этом не узнала, кнопка остаётся
     * в положении «Установка». Сверяем состояние с системой: когда сессии уже нет, возвращаем кнопку.
     */
    static void recoverStuck(final Context c) {
        final List<String> pk = Installs.installing();
        if (pk.isEmpty()) return;
        App.io.execute(new Runnable() {
            @Override public void run() {
                final PackageInstaller pi = c.getPackageManager().getPackageInstaller();
                for (final String pkg : pk) {
                    Integer id = Installs.sessionOf(pkg);
                    if (id == null) continue;                    // режим Intent или подготовка — сессии нет
                    boolean alive;
                    try { alive = pi.getSessionInfo(id) != null; } catch (Throwable t) { continue; }
                    if (alive) continue;
                    App.main.post(new Runnable() {
                        @Override public void run() {
                            if (Installs.get(pkg).kind != Installs.INSTALLING) return;
                            resetAfterAbort(c, pkg);
                        }
                    });
                }
            }
        });
    }

    /** Общая обработка успешной установки (системный установщик и режим root). */
    static void onInstalled(Context c, String pkg, String label) {
        try { c.getSystemService(NotificationManager.class).cancel(pkg.hashCode()); } catch (Throwable ignored) { }
        Installs.set(pkg, new Installs.St(Installs.SUCCESS));
        Installs.clearSession(pkg);
        ApkCache.keepOrDelete(c, pkg);
        if (!App.inForeground()) notifyDone(c, pkg, label, "Установлено", openAppIntent(c, pkg));
    }

    /** Возвращает кнопку в исходное положение после отмены установки: файлы остаются «готовыми», если они есть. */
    static void resetAfterAbort(final Context c, final String pkg) {
        Runnable r = new Runnable() {
            @Override public void run() {
                Installs.clearSession(pkg);
                try { c.getSystemService(NotificationManager.class).cancel(pkg.hashCode()); } catch (Throwable ignored) { }
                List<File> files = listFiles(c, pkg);
                if (files.isEmpty()) Installs.set(pkg, new Installs.St(Installs.IDLE));
                else { Installs.putReady(pkg, files); Installs.set(pkg, new Installs.St(Installs.READY)); }
            }
        };
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) r.run(); else App.main.post(r);
    }

    /** Кнопка «Отмена» во время установки: закрываем сессию установщика (или root-команду) и сбрасываем состояние. */
    static void cancelInstall(final Context c, final String pkg) {
        final Integer id = Installs.sessionOf(pkg);
        if (id != null) {
            App.io.execute(new Runnable() {
                @Override public void run() {
                    try { c.getPackageManager().getPackageInstaller().abandonSession(id); } catch (Throwable ignored) { }
                }
            });
        }
        if (RootInstaller.isRunning(pkg)) { Installs.cancel(pkg); RootInstaller.cancel(pkg); return; }   // сбросит commitRoot сам
        resetAfterAbort(c, pkg);
    }

    private static void commitRoot(Context c, String pkg, String label, List<File> apks) {
        Installs.set(pkg, new Installs.St(Installs.INSTALLING, "Установка (root)…"));
        RootInstaller.Outcome o;
        try { o = RootInstaller.install(pkg, apks); }
        catch (IOException e) { o = new RootInstaller.Outcome(String.valueOf(e.getMessage()), false); }
        if (Installs.isCancelled(pkg)) { Installs.clearCancel(pkg); resetAfterAbort(c, pkg); return; }
        if (o.error == null) { onInstalled(c, pkg, label); return; }
        Installs.set(pkg, new Installs.St(Installs.FAILED, o.error));
        if (o.badFile) deleteRec(workDir(c, pkg));        // остальное (нет места, другая подпись) — файл остаётся для повтора
    }

    static void deleteRec(File f) {
        if (f == null || !f.exists()) return;
        File[] ch = f.listFiles();
        if (ch != null) for (File x : ch) deleteRec(x);
        f.delete();
    }

    /** Отправляет файлы в сессию PackageInstaller. Системный диалог подтверждения покажет InstallReceiver. */
    static void commit(Context c, String pkg, String label, List<File> apks) throws IOException {
        if (Prefs.installerMode() == 2) {
            if (RootInstaller.available()) { commitRoot(c, pkg, label, apks); return; }
            Installs.set(pkg, new Installs.St(Installs.INSTALLING, "Root недоступен — обычная установка…"));
        }
        // Режим «Intent» умеет ставить только один APK; приложения со splits идут через сессию.
        if (Prefs.installerMode() == 1 && apks.size() == 1) { commitIntent(c, pkg, label, apks.get(0)); return; }
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(pkg);
        int id = pi.createSession(p);
        Installs.setSession(pkg, id);
        PackageInstaller.Session s = pi.openSession(id);
        try {
            int n = 0;
            for (File apk : apks) {
                try (InputStream in = new FileInputStream(apk); OutputStream out = s.openWrite("p" + (n++) + ".apk", 0, apk.length())) {
                    byte[] buf = new byte[65536];
                    int r;
                    while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                    s.fsync(out);
                }
            }
            Intent i = new Intent(c, InstallReceiver.class).setAction(InstallReceiver.ACTION)
                    .putExtra("pkg", pkg).putExtra("label", label);
            PendingIntent pend = PendingIntent.getBroadcast(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
            Installs.set(pkg, new Installs.St(Installs.INSTALLING, "Подтвердите установку"));
            s.commit(pend.getIntentSender());
        } catch (IOException | RuntimeException e) {
            s.abandon();
            throw e;
        } finally {
            s.close();
        }
    }

    private static void commitIntent(Context c, String pkg, String label, File apk) {
        Intent i = new Intent(Intent.ACTION_INSTALL_PACKAGE)
                .setDataAndType(ApkProvider.uriFor(pkg, apk), "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true);
        List<File> files = new ArrayList<>();
        files.add(apk);
        // Результат этого установщика нам не приходит: оставляем файл «готовым», страница приложения сама увидит установку.
        Installs.putReady(pkg, files);
        if (App.inForeground()) {
            try {
                c.startActivity(i);
                Installs.set(pkg, new Installs.St(Installs.READY));
                return;
            } catch (Throwable ignored) { }
        }
        Installs.set(pkg, new Installs.St(Installs.READY));
        notifyAction(c, pkg, label, "Нажмите, чтобы установить", i);
    }

    /** Ставит уже скачанные файлы (режим без автоустановки или повтор после отмены). */
    static void commitReady(final Context c, final String pkg, final String label) {
        Installs.set(pkg, new Installs.St(Installs.INSTALLING, "Подготовка установки…"));
        App.io.execute(new Runnable() {
            @Override public void run() {
                try {
                    List<File> files = Installs.takeReady(pkg);
                    if (files == null) files = listFiles(c, pkg);
                    if (files.isEmpty()) throw new IOException("Файлы удалены — скачайте заново");
                    commit(c, pkg, label, files);
                } catch (Throwable t) {
                    Installs.set(pkg, new Installs.St(Installs.FAILED, Http.friendly(t)));
                }
            }
        });
    }

    static List<File> listFiles(Context c, String pkg) {
        List<File> out = new ArrayList<>();
        File[] fs = workDir(c, pkg).listFiles();
        if (fs != null) for (File f : fs) if (f.isFile() && !f.getName().endsWith(".tmp")) out.add(f);
        return out;
    }

    static void notifyAction(Context c, String pkg, String label, String text, Intent target) {
        notifyOn(c, CH_INST, pkg, label, text, target);
    }

    /** Уведомление «Установлено» живёт в своём канале, отдельно от запросов подтверждения установки. */
    static void notifyDone(Context c, String pkg, String label, String text, Intent target) {
        notifyOn(c, CH_DONE, pkg, label, text, target);
    }

    private static void notifyOn(Context c, String channel, String pkg, String label, String text, Intent target) {
        try {
            ensureChannels(c);
            PendingIntent pi = PendingIntent.getActivity(c, pkg.hashCode(), target,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(c, channel)
                    .setSmallIcon(R.drawable.ic_notify).setColor(0xFF0A6EFF).setLargeIcon(largeIcon(c))
                    .setContentTitle(label).setContentText(text)
                    .setContentIntent(pi).setAutoCancel(true).build();
            c.getSystemService(NotificationManager.class).notify(pkg.hashCode(), n);
        } catch (Throwable ignored) { }
    }

    static Intent openAppIntent(Context c, String pkg) {
        return new Intent(c, MainActivity.class).putExtra("open_pkg", pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }
}
