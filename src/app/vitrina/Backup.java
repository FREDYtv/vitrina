package app.vitrina;

import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

/** Экспорт и импорт настроек, избранного и истории одним текстом (JSON). Идентификатор устройства не включается. */
public class Backup {
    private static final String[] STR = {"hist", "favs", "recent", "ignored", "saved_meta"};

    static String export() throws Exception {
        JSONObject o = new JSONObject();
        o.put("app", "vitrina");
        o.put("v", 1);
        SharedPreferences sp = Prefs.sp;
        for (String k : Prefs.BOOL_KEYS) if (sp.contains(k)) o.put(k, sp.getBoolean(k, false));
        for (String k : Prefs.INT_KEYS) if (sp.contains(k)) o.put(k, sp.getInt(k, 0));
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
            for (String k : Prefs.BOOL_KEYS) if (o.has(k)) { e.putBoolean(k, o.getBoolean(k)); n++; }
            for (String k : Prefs.INT_KEYS) {
                if (!o.has(k)) continue;
                int v = o.getInt(k);
                if (k.equals("theme")) v = clamp(v, 0, 2);
                if (k.equals("accent")) v = clamp(v, 0, T.ACCENT_NAMES.length - 1);
                if (k.equals("installer")) v = clamp(v, 0, 2);
                if (k.equals("saver")) v = clamp(v, 0, 2);
                if (k.equals("start_tab")) v = clamp(v, -1, 2);
                e.putInt(k, v);
                n++;
            }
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

    /** Значения из чужой или старой копии не должны ронять экраны (индексы тем, акцентов и т. п.). */
    private static int clamp(int v, int lo, int hi) { return v < lo ? lo : v > hi ? hi : v; }
}
