package app.vitrina;

import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Random;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONObject;

/**
 * Транспорт для backapi.rustore.ru. Повторяет запросы официального клиента: версионные заголовки,
 * deviceId и X-Client-Signature (nonce → HMAC-SHA256). Протокол подписи — по открытому клиенту OpenStore (GPLv3).
 */
public class Http {
    static final String BASE = "https://backapi.rustore.ru/";
    private static final String NONCE_URL = "https://api.rustore.ru/v1/secure/nonce";

    // Профиль клиента, который «представляет» приложение серверу.
    static final String VER_CODE = "1105003", VER_NAME = "1.107.0.3";
    private static final String UA = "RuStore/" + VER_NAME + " (Android 17; SDK 37; arm64-v8a; Google Pixel 8 Pro; ru)";
    private static final byte[] HMAC_KEY = Base64.decode("K+eeiCbnVFnZ71KEVal0g5siHaX6v6drh8upeLgEPoU=", Base64.NO_WRAP);
    private static final byte[] APK_CERT = Base64.decode("Zh8ggo73gN4LebxZ8mowhkMWNV8w5Pkc+hSiB5GDmRQ=", Base64.NO_WRAP);
    // Запасные версии клиента на случай отказа сервера по заголовку.
    private static final String[] VER_FALLBACK = {VER_CODE, "1105001", "110802"};
    private static volatile int verIdx = 0;

    static class HttpError extends IOException {
        final int code;
        HttpError(int code, String msg) { super(msg); this.code = code; }
    }

    /** Для проверки и загрузки обновлений: тип самого устройства, а не каталога, открытого для просмотра. */
    static final ThreadLocal<Boolean> forcedTv = new ThreadLocal<>();

    static String deviceType() {
        Boolean f = forcedTv.get();
        return (f != null ? f : Prefs.tv()) ? "tv" : "mobile";
    }

    // ---- идентификатор устройства ----

    static synchronized String deviceId() {
        String id = Prefs.sp.getString("device_id", null);
        if (id == null) {
            Random r = new Random();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) sb.append(String.format("%02x", r.nextInt(256)));
            int m = "Google".hashCode(), mo = "Pixel 8 Pro".hashCode(), h = "husky".hashCode();
            int suffix = h + (h + (mo + m * 31) * 31) * 31;
            id = sb + "-" + suffix;
            Prefs.sp.edit().putString("device_id", id).apply();
        }
        return id;
    }

    // ---- подпись ----

    private static synchronized String signature(boolean forceRefresh) {
        String sig = forceRefresh ? null : Prefs.sp.getString("sig", null);
        if (sig != null) return sig;
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(NONCE_URL).openConnection();
            try {
                c.setRequestMethod("POST");
                c.setConnectTimeout(12000);
                c.setReadTimeout(15000);
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(0);
                c.setRequestProperty("deviceId", deviceId());
                c.getOutputStream().close();
                if (c.getResponseCode() != 200) return null;
                byte[] nonce = Base64.decode(new JSONObject(readAll(c.getInputStream())).getString("nonce"), Base64.NO_WRAP);
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(HMAC_KEY, "HmacSHA256"));
                mac.update(nonce);
                sig = Base64.encodeToString(mac.doFinal(APK_CERT), Base64.NO_WRAP);
                Prefs.sp.edit().putString("sig", sig).apply();
                return sig;
            } finally { c.disconnect(); }
        } catch (Exception e) {
            return null;
        }
    }

    /** Для диагностики: принудительно запрашивает новую подпись, true — получена. */
    static boolean refreshSignature() { return signature(true) != null; }

    // ---- запросы ----

    static String apiGet(String path) throws IOException { return api("GET", path, null); }
    static String apiPost(String path, String body) throws IOException { return api("POST", path, body); }

    private static String api(String method, String path, String body) throws IOException {
        HttpError last = null;
        boolean refreshed = false;
        for (int n = 0; n < VER_FALLBACK.length; n++) {
            int idx = (verIdx + n) % VER_FALLBACK.length;
            while (true) {
                try {
                    String r = request(method, BASE + path, body, VER_FALLBACK[idx], signature(false));
                    verIdx = idx;
                    return r;
                } catch (HttpError e) {
                    last = e;
                    if (e.code == 419 && !refreshed) {          // подпись устарела — берём новую nonce и повторяем
                        refreshed = true;
                        signature(true);
                        continue;
                    }
                    if (e.code != 400 && e.code != 417 && e.code != 419) throw e;
                    break;                                      // пробуем следующую версию клиента
                }
            }
        }
        throw last != null ? last : new IOException("Нет ответа от RuStore");
    }

    private static String request(String method, String url, String body, String ver, String sig) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setRequestMethod(method);
            c.setConnectTimeout(12000);
            c.setReadTimeout(20000);
            c.setRequestProperty("ruStoreVerCode", ver);
            c.setRequestProperty("ruStoreVerName", VER_NAME);
            c.setRequestProperty("androidSdkVer", "37");
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("deviceType", deviceType());
            c.setRequestProperty("deviceId", deviceId());
            c.setRequestProperty("Accept", "application/json");
            if (sig != null) c.setRequestProperty("X-Client-Signature", sig);
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream os = c.getOutputStream()) { os.write(body.getBytes("UTF-8")); }
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String text = in == null ? "" : readAll(in);
            if (code >= 400) throw new HttpError(code, "HTTP " + code);
            return text;
        } finally {
            c.disconnect();
        }
    }

    /** Заголовки для запросов к CDN с файлами. */
    static void cdnHeaders(HttpURLConnection c) {
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("ruStoreVerCode", VER_CODE);
    }

    static String readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toString("UTF-8");
        } finally { in.close(); }
    }

    static String friendly(Throwable t) {
        if (t instanceof java.net.UnknownHostException) return "Нет подключения к интернету";
        if (t instanceof java.net.SocketTimeoutException) return "Сервер долго не отвечает";
        if (t instanceof javax.net.ssl.SSLException) return "Ошибка защищённого соединения";
        if (t instanceof HttpError) {
            int c = ((HttpError) t).code;
            if (c == 403 || c == 419) return "RuStore отклонил запрос (HTTP " + c + "). Возможно, сервер сменил проверку клиентов.";
            if (c == 404) return "Не найдено";
            if (c >= 500) return "Сервер RuStore временно недоступен (HTTP " + c + ")";
        }
        String m = t.getMessage();
        return m == null || m.isEmpty() ? "Не удалось загрузить данные" : m;
    }
}
