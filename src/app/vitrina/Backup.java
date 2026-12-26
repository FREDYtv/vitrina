package app.vitrina;

import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

/** Экспорт и импорт настроек, избранного и истории одним текстом (JSON). Идентификатор устройства не включается. */
public class Backup {
    private static final String[] BOOL = {"auto", "wifi_only", "tv", "check_start", "hist_on", "amoled", "show_recent", "show_favs", "two_rows", "home_full", "search_bottom", "home_daily"};
    private static final String[] INT = {"theme", "accent", "installer", "upd_src", "bg_hours", "img_mb", "start_tab", "saver", "apk_keep_h", "shelves", "split_save", "pkg_mode", "dl_threads", "dl_parallel", "catalog"};
    private static final String[] STR = {"hist", "favs", "recent", "ignored"};

    static String export() throws Exception {
        JSONObject o = new JSONObject();
        o.put("app", "vitrina");
        o.put("v", 1);
        SharedPreferences sp = Prefs.sp;
        for (String k : BOOL) if (sp.contains(k)) o.put(k, sp.getBoolean(k, false));
        for (String k : INT) if (sp.contains(k)) o.put(k, sp.getInt(k, 0));
        for (String k : STR) if (sp.contains(k)) o.put(k, sp.getString(k, ""));
        return o.toString(2);
    }

    /** Возвращает число восстановленных пунктов. Бросает исключение с понятным текстом, если копия некорректна. */
    static int restore(String text) throws Exception {
        if (text == null || text.length() > 500_000) throw new Exception("Буфер обмена пуст или слишком большой");
        JSONObject o;
        try { o = new JSONObject(text.trim()); } catch (Exception e) { throw new Exception("В буфере обмена нет копии Витрины"); }
        if (!"vitrina".equals(o.optString("app"))) throw new Exception("Это не копия Витрины");
        SharedPreferences.Editor e = Prefs.sp.edit();
        int n = 0;
        try {
            for (String k : BOOL) if (o.has(k)) { e.putBoolean(k, o.getBoolean(k)); n++; }
            for (String k : INT) if (o.has(k)) { e.putInt(k, o.getInt(k)); n++; }
            for (String k : STR) {
                if (!o.has(k)) continue;
                String s = o.getString(k);
                if (!k.equals("ignored")) new JSONArray(s);      // проверяем, что список — корректный JSON
                e.putString(k, s);
                n++;
            }
        } catch (Exception ex) {
            throw new Exception("Копия повреждена");
        }
        e.apply();
        return n;
    }
}
