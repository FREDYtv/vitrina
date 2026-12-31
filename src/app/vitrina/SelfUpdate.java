package app.vitrina;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Обновление самой Витрины через GitHub Releases. Последний релиз запрашивается по нажатию «Проверить обновление Витрины»
 * и автоматически при открытии главного экрана (не чаще раза в 12 часов) — только для плашки «Доступно обновление».
 * Обращается к api.github.com и github.com (при скачивании), больше ни к чему.
 * Перед установкой проверяет контрольную сумму файла (из релиза) и подпись: сертификат APK должен совпасть с релизным ключом проекта.
 */
final class SelfUpdate {
    private SelfUpdate() { }

    /** Репозиторий с релизами. Форк подставляет свой. */
    static final String REPO = "FREDYtv/vitrina";
    /** SHA-256 сертификата релизного ключа проекта (docs/SIGNING.md). При смене ключа в форке замените. */
    static final String RELEASE_SHA256 = "0CE7595569FB6BE393671C894570658AE18EE9C2DF5E914E73B7374C36308435";

    private static final String API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final String DL_PREFIX = "https://github.com/" + REPO + "/releases/download/";
    private static final long MAX_APK = 40L << 20;

    static class Release {
        String tag = "", name = "", notes = "", url = "", file = "", sha256;
        long size;
    }

    interface Progress { void on(long done, long total); }

    // ---- плашка «Доступно обновление» на главной (фоновая проверка не чаще раза в 12 часов) ----

    interface OnRelease { void onRelease(Release r); }

    private static final Object LOCK = new Object();
    private static volatile Release latestKnown;
    private static volatile long checkedAt, failedAt;
    private static volatile boolean checking;
    private static final long CHECK_EVERY = 12L * 3600 * 1000, RETRY_AFTER_FAIL = 10L * 60 * 1000;

    /** Есть ли более новая версия, чем установленная (по последнему ответу GitHub), или null. */
    static Release newer(Context c) {
        Release r = latestKnown;
        if (r == null || r.tag.isEmpty() || r.url.isEmpty()) return null;
        return UpdateMath.isNewer(r.tag, Util.installedVersionName(c, c.getPackageName())) ? r : null;
    }

    /**
     * Фоновая проверка последнего релиза GitHub для плашки на главной: не чаще раза в 12 часов
     * (после ошибки — не чаще раза в 10 минут). Callback вызывается в главном потоке.
     */
    static void checkForBanner(final Context c, final OnRelease cb) {
        final Context app = c.getApplicationContext();
        long now = System.currentTimeMillis();
        boolean fresh = checkedAt > 0 && now - checkedAt < CHECK_EVERY;
        boolean waitRetry = failedAt > 0 && now - failedAt < RETRY_AFTER_FAIL;
        if (fresh || waitRetry || checking) {
            if (fresh && cb != null) App.main.post(new Runnable() { @Override public void run() { cb.onRelease(newer(app)); } });
            return;
        }
        synchronized (LOCK) {
            if (checking) return;
            checking = true;
        }
        App.io.execute(new Runnable() {
            @Override public void run() {
                Release res = null;
                try { res = latest(app); } catch (Throwable ignored) { }
                if (res != null) { latestKnown = res; checkedAt = System.currentTimeMillis(); failedAt = 0; }
                else { failedAt = System.currentTimeMillis(); }
                checking = false;
                if (cb != null) {
                    final Release out = newer(app);
                    App.main.post(new Runnable() { @Override public void run() { cb.onRelease(out); } });
                }
            }
        });
    }

    private static HttpURLConnection open(Context c, String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        h.setRequestProperty("User-Agent", "Vitrina/" + Util.installedVersionName(c, c.getPackageName()) + " (self-update)");
        return h;
    }

    /** Последний опубликованный релиз (без черновиков и пред-релизов). */
    static Release latest(Context c) throws IOException {
        HttpURLConnection h = open(c, API);
        h.setRequestProperty("Accept", "application/vnd.github+json");
        try {
            int code = h.getResponseCode();
            if (code == 404) throw new IOException("На GitHub пока нет опубликованных релизов Витрины");
            if (code == 403 || code == 429) throw new IOException("GitHub временно ограничил число запросов. Попробуйте через несколько минут");
            if (code != 200) throw new IOException("GitHub ответил HTTP " + code);
            JSONObject j = new JSONObject(Http.readAll(h.getInputStream()));
            Release r = new Release();
            r.tag = j.optString("tag_name", "");
            r.name = j.optString("name", "");
            r.notes = UpdateMath.notes(j.optString("body", ""), 700);
            String body = j.optString("body", "");
            JSONArray assets = j.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    String name = a.optString("name", ""), url = a.optString("browser_download_url", "");
                    if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(".apk") || !url.startsWith(DL_PREFIX)) continue;
                    r.file = name;
                    r.url = url;
                    r.size = a.optLong("size", 0);
                    r.sha256 = UpdateMath.sha256(a.optString("digest", null), body);
                    break;
                }
            }
            if (r.tag.isEmpty()) throw new IOException("Непонятный ответ GitHub");
            return r;
        } catch (JSONException e) {
            throw new IOException("Непонятный ответ GitHub");
        } finally {
            h.disconnect();
        }
    }

    /**
     * Скачивает APK в рабочую папку Витрины и проверяет его: размер, SHA-256 из релиза, пакет, версию и подпись.
     * Любое несовпадение — исключение с понятным текстом, файл удаляется.
     */
    static File download(Context c, Release r, Progress p) throws IOException {
        if (r.url.isEmpty()) throw new IOException("В релизе нет файла APK");
        File dir = Installer.workDir(c, c.getPackageName());
        Installer.deleteRec(dir);
        if (!dir.mkdirs() && !dir.isDirectory()) throw new IOException("Не удалось создать папку для загрузки");
        File tmp = new File(dir, "update.tmp");
        File out = new File(dir, "Vitrina-" + r.tag.replaceAll("[^0-9A-Za-z._-]", "") + ".apk");
        HttpURLConnection h = open(c, r.url);
        try {
            int code = h.getResponseCode();
            if (code != 200) throw new IOException("GitHub ответил HTTP " + code);
            long len = Http.contentLength(h);
            if (len > MAX_APK || r.size > MAX_APK) throw new IOException("Файл слишком большой для Витрины");
            long total = len > 0 ? len : r.size;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            long done = 0;
            try (InputStream in = h.getInputStream(); FileOutputStream os = new FileOutputStream(tmp)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    os.write(buf, 0, n);
                    md.update(buf, 0, n);
                    done += n;
                    if (done > MAX_APK) throw new IOException("Файл слишком большой для Витрины");
                    if (p != null) p.on(done, total);
                }
            }
            if (r.size > 0 && done != r.size) throw new IOException("Размер файла не совпал с указанным в релизе: загрузка оборвалась");
            if (r.sha256 != null && !r.sha256.equals(hex(md.digest()))) {
                throw new IOException("Контрольная сумма не совпала: файл повреждён или подменён. Установка отменена.");
            }
            if (!tmp.renameTo(out)) throw new IOException("Не удалось сохранить файл");
            verify(c, out);
            return out;
        } catch (IOException e) {
            Installer.deleteRec(dir);
            throw e;
        } catch (Exception e) {
            Installer.deleteRec(dir);
            throw new IOException(e.getMessage() == null ? "Не удалось загрузить обновление" : e.getMessage());
        } finally {
            h.disconnect();
        }
    }

    /** Файл должен быть Витриной, новее установленной, и подписан релизным ключом проекта. */
    @SuppressWarnings("deprecation")
    static void verify(Context c, File apk) throws IOException {
        PackageManager pm = c.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo pi = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
        if (pi == null) throw new IOException("Файл повреждён: система не смогла его прочитать");
        if (!c.getPackageName().equals(pi.packageName)) throw new IOException("В релизе лежит не Витрина (другой пакет). Установка отменена.");
        long vc = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        if (vc <= Util.installedVersion(c, c.getPackageName())) throw new IOException("В релизе нет более новой сборки, чем установленная");
        byte[] cert;
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                if (pi.signingInfo == null || pi.signingInfo.hasMultipleSigners()) throw new IOException("Не удалось прочитать подпись файла");
                cert = pi.signingInfo.getApkContentsSigners()[0].toByteArray();
            } else {
                if (pi.signatures == null || pi.signatures.length != 1) throw new IOException("Не удалось прочитать подпись файла");
                cert = pi.signatures[0].toByteArray();
            }
            String fp = hex(MessageDigest.getInstance("SHA-256").digest(cert));
            if (!UpdateMath.sameFingerprint(fp, RELEASE_SHA256)) {
                throw new IOException("Подпись файла не совпадает с релизным ключом проекта. Установка отменена.");
            }
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException("Не удалось проверить подпись файла");
        }
    }

    private static String hex(byte[] d) {
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
