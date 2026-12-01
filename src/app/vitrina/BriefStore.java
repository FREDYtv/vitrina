package app.vitrina;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Список кратких карточек приложений в SharedPreferences (избранное, недавние). */
public class BriefStore {
    static List<Models.Brief> list(String key) {
        List<Models.Brief> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(Prefs.sp.getString(key, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Models.Brief b = new Models.Brief();
                b.pkg = o.optString("p"); b.name = o.optString("n"); b.icon = o.optString("i"); b.desc = o.optString("d");
                b.appId = o.optLong("a"); b.rating = o.optDouble("r", 0); b.downloads = o.optString("l");
                if (!b.pkg.isEmpty()) out.add(b);
            }
        } catch (Exception ignored) { }
        return out;
    }

    static void save(String key, List<Models.Brief> l) {
        JSONArray a = new JSONArray();
        try {
            for (Models.Brief x : l) {
                a.put(new JSONObject().put("p", x.pkg).put("n", x.name).put("i", x.icon).put("d", x.desc)
                        .put("a", x.appId).put("r", x.rating).put("l", x.downloads));
            }
        } catch (Exception ignored) { }
        Prefs.sp.edit().putString(key, a.toString()).apply();
    }
}
