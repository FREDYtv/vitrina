package app.vitrina;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Тихая установка через root (по желанию пользователя, режим «Root» в настройках): команды {@code pm install} выполняются
 * под {@code su}, подтверждение каждой установки в системном окне не требуется. Ничего, кроме стандартных команд
 * {@code pm}, не используется; без root-доступа режим недоступен.
 */
final class RootInstaller {
    private RootInstaller() { }

    private static final Object LOCK = new Object();              // ставим по одному: так надёжнее
    private static final ConcurrentHashMap<String, Process> running = new ConcurrentHashMap<>();
    private static volatile long checkedAt;
    private static volatile boolean checkedOk;

    /** Результат выполнения команды под su. */
    static final class Result {
        final int code;
        final String out;
        Result(int code, String out) { this.code = code; this.out = out; }
    }

    // ---------- чистая логика (проверяется тестами без Android) ----------

    static String quote(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    static String installCmd(String path) { return "pm install -r -i app.vitrina " + quote(path); }

    static String createCmd(long totalBytes) { return "pm install-create -r -i app.vitrina -S " + totalBytes; }

    static String writeCmd(int session, String name, File apk) {
        return "pm install-write -S " + apk.length() + " " + session + " " + name + " " + quote(apk.getPath());
    }

    static String commitCmd(int session) { return "pm install-commit " + session; }

    private static final Pattern SESSION = Pattern.compile("\\[(\\d+)]");

    /** «Success: created install session [1234]» → 1234, иначе -1. */
    static int parseSession(String out) {
        if (out == null) return -1;
        Matcher m = SESSION.matcher(out);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    static boolean isSuccess(String out) { return out != null && out.contains("Success"); }

    /** Понятное объяснение ошибки {@code pm}. */
    static String explain(String out) {
        String o = out == null ? "" : out.trim();
        if (o.contains("INSTALL_FAILED_UPDATE_INCOMPATIBLE") || o.contains("INSTALL_FAILED_SHARED_USER_INCOMPATIBLE"))
            return "Подпись отличается от уже установленной версии. Удалите её и повторите.";
        if (o.contains("INSTALL_FAILED_INSUFFICIENT_STORAGE")) return "Не хватает места на устройстве.";
        if (o.contains("INSTALL_FAILED_VERSION_DOWNGRADE")) return "Установлена более новая версия.";
        if (o.contains("INSTALL_FAILED_OLDER_SDK")) return "Приложение требует более новую версию Android.";
        if (o.contains("INSTALL_FAILED_NO_MATCHING_ABIS") || o.contains("INSTALL_FAILED_CPU_ABI_INCOMPATIBLE"))
            return "Приложение не подходит под архитектуру процессора.";
        if (o.contains("INSTALL_FAILED_INVALID_APK") || o.contains("INSTALL_PARSE_FAILED") || o.contains("INSTALL_FAILED_NO_CERTIFICATES"))
            return "Файл приложения повреждён.";
        return o.isEmpty() ? "Не удалось установить через root." : "Установка через root не удалась: " + o;
    }

    /** Файл негоден (его стоит скачать заново), а не просто мешают внешние причины вроде нехватки места. */
    static boolean isBadFile(String out) {
        String o = out == null ? "" : out;
        return o.contains("INSTALL_FAILED_INVALID_APK") || o.contains("INSTALL_PARSE_FAILED")
                || o.contains("INSTALL_FAILED_NO_CERTIFICATES") || o.contains("INSTALL_FAILED_OLDER_SDK")
                || o.contains("INSTALL_FAILED_NO_MATCHING_ABIS") || o.contains("INSTALL_FAILED_CPU_ABI_INCOMPATIBLE");
    }

    // ---------- выполнение под su ----------

    /** Выполняет команду под su и ждёт завершения. {@code tag} позволяет отменить выполнение. */
    static Result run(String tag, String cmd, long timeoutSec) throws IOException {
        Process p = new ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start();
        if (tag != null) running.put(tag, p);
        try {
            final InputStream in = p.getInputStream();
            final ByteArrayOutputStream buf = new ByteArrayOutputStream();
            Thread reader = new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        byte[] b = new byte[4096];
                        int n;
                        while ((n = in.read(b)) > 0) synchronized (buf) { buf.write(b, 0, n); }
                    } catch (IOException ignored) { }
                }
            });
            reader.start();
            boolean done;
            long deadline = System.currentTimeMillis() + timeoutSec * 1000L;
            try {
                // Process.waitFor(timeout, unit) появился только в Android 8.0 — ждём опросом
                done = false;
                while (System.currentTimeMillis() < deadline) {
                    try { p.exitValue(); done = true; break; }
                    catch (IllegalThreadStateException e) { Thread.sleep(120); }
                }
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); p.destroy(); throw new IOException("Установка прервана"); }
            if (!done) { p.destroy(); throw new IOException("Команда root выполнялась слишком долго"); }
            try { reader.join(2000); } catch (InterruptedException ignored) { }
            String out;
            synchronized (buf) { out = buf.toString("UTF-8"); }
            return new Result(p.exitValue(), out.trim());
        } finally {
            if (tag != null) running.remove(tag);
        }
    }

    /** Есть ли root-доступ: {@code su -c id} возвращает uid=0. Результат помнится минуту. */
    static boolean available() {
        long now = System.currentTimeMillis();
        if (now - checkedAt < 60_000) return checkedOk;
        boolean ok;
        try { ok = run(null, "id", 15).out.contains("uid=0"); }
        catch (Throwable t) { ok = false; }
        checkedOk = ok;
        checkedAt = now;
        return ok;
    }

    static void forgetCheck() { checkedAt = 0; }

    /** Прерывает идущую установку этого пакета. */
    static void cancel(String pkg) {
        Process p = running.get(pkg);
        if (p != null) p.destroy();
    }

    /** Итог установки: error == null — успех; badFile — файл негоден и его стоит скачать заново. */
    static final class Outcome {
        final String error;
        final boolean badFile;
        Outcome(String error, boolean badFile) { this.error = error; this.badFile = badFile; }
    }

    private static Outcome fail(String out) { return new Outcome(explain(out), isBadFile(out)); }

    static boolean isRunning(String pkg) { return running.containsKey(pkg); }

    /** Ставит приложение под root. */
    static Outcome install(String pkg, List<File> apks) throws IOException {
        synchronized (LOCK) {
            Result r;
            if (apks.size() == 1) {
                r = run(pkg, installCmd(apks.get(0).getPath()), 600);
                return isSuccess(r.out) ? new Outcome(null, false) : fail(r.out);
            }
            long total = 0;
            for (File f : apks) total += f.length();
            r = run(pkg, createCmd(total), 60);
            int id = parseSession(r.out);
            if (id < 0) return fail(r.out);
            try {
                int n = 0;
                for (File f : apks) {
                    r = run(pkg, writeCmd(id, "p" + (n++) + ".apk", f), 600);
                    if (!isSuccess(r.out)) { abandon(pkg, id); return fail(r.out); }
                }
                r = run(pkg, commitCmd(id), 600);
                return isSuccess(r.out) ? new Outcome(null, false) : fail(r.out);
            } catch (IOException e) {
                abandon(pkg, id);
                throw e;
            }
        }
    }

    private static void abandon(String pkg, int id) {
        try { run(null, "pm install-abandon " + id, 30); } catch (Throwable ignored) { }
    }
}
