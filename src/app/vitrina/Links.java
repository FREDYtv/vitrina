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
    static Target parse(Uri u) {
        if (u == null || u.getHost() == null) return null;
        String host = u.getHost().toLowerCase();
        List<String> seg = u.getPathSegments();
        String pkg = null;
        if ((host.equals("www.rustore.ru") || host.equals("rustore.ru")) && seg.size() >= 3
                && seg.get(0).equals("catalog") && seg.get(1).equals("app")) {
            pkg = seg.get(2);
        } else if (host.equals("apps.rustore.ru") && seg.size() >= 2 && seg.get(0).equals("app")) {
            pkg = seg.get(1);
        } else if (host.endsWith("rustore.ru") && !seg.isEmpty() && seg.get(0).equals("instruction")) {
            pkg = u.getQueryParameter("utm_campaign");
        }
        if (pkg == null || !PKG.matcher(pkg).matches()) return null;
        Target t = new Target();
        t.pkg = pkg;
        return t;
    }

    /** Сколько доменов RuStore включено для открытия в Витрине (Android 12+). */
    static String status(Context c) {
        if (Build.VERSION.SDK_INT < 31) return "";
        try {
            DomainVerificationManager m = c.getSystemService(DomainVerificationManager.class);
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
