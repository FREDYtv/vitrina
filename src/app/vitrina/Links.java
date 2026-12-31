package app.vitrina;

import android.content.Context;
import android.content.pm.verify.domain.DomainVerificationManager;
import android.content.pm.verify.domain.DomainVerificationUserState;
import android.net.Uri;
import android.os.Build;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Разбор ссылок RuStore, которые открываются в Витрине. */
public class Links {
    private static final Pattern PKG = Pattern.compile("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$");

    static class Target { String pkg; }

    /** www.rustore.ru/catalog/app/<пакет>, apps.rustore.ru/app/<пакет>, rustore.ru/instruction?utm_campaign=<пакет>. */
    static Target parse(Uri u) { return u == null ? null : parseUrl(u.toString()); }

    /** То же по строке URL — без android.net.Uri, чтобы проверялось обычным JVM-тестом. */
    static Target parseUrl(String url) {
        if (url == null) return null;
        try {
            java.net.URI uri = new java.net.URI(url.trim());
            String host = uri.getHost();
            if (host == null) return null;
            host = host.toLowerCase(java.util.Locale.ROOT);
            String path = uri.getPath() == null ? "" : uri.getPath();
            List<String> seg = new java.util.ArrayList<>();
            for (String s : path.split("/")) if (!s.isEmpty()) seg.add(s);
            String pkg = null;
            if ((host.equals("www.rustore.ru") || host.equals("rustore.ru")) && seg.size() >= 3
                    && seg.get(0).equals("catalog") && seg.get(1).equals("app")) {
                pkg = seg.get(2);
            } else if (host.equals("apps.rustore.ru") && seg.size() >= 2 && seg.get(0).equals("app")) {
                pkg = seg.get(1);
            } else if (host.endsWith("rustore.ru") && !seg.isEmpty() && seg.get(0).equals("instruction")) {
                pkg = queryParam(uri.getRawQuery(), "utm_campaign");
            }
            if (pkg == null || !PKG.matcher(pkg).matches()) return null;
            Target t = new Target();
            t.pkg = pkg;
            return t;
        } catch (Exception e) { return null; }
    }

    private static String queryParam(String query, String key) {
        if (query == null) return null;
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(key)) {
                try { return java.net.URLDecoder.decode(pair.substring(eq + 1), "UTF-8"); } catch (Exception e) { return null; }
            }
        }
        return null;
    }

    /** Сколько доменов RuStore включено для открытия в Витрине (Android 12+). */
    static String status(Context c) {
        if (Build.VERSION.SDK_INT < 31) return "";
        try {
            DomainVerificationManager m = (DomainVerificationManager) c.getSystemService("domain_verification");
            DomainVerificationUserState st = m.getDomainVerificationUserState(c.getPackageName());
            int on = 0, total = 0;
            for (Map.Entry<String, Integer> e : st.getHostToStateMap().entrySet()) {
                total++;
                if (e.getValue() != DomainVerificationUserState.DOMAIN_STATE_NONE) on++;
            }
            if (total == 0) return "";
            return on == 0 ? "Выключено" : on + " из " + total;
        } catch (Throwable t) {
            return "";
        }
    }
}
