package app.vitrina;

import android.os.Build;
import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class Api {
    static final String[][] SORTS = {
            {"NEW_FIRST", "Новые"}, {"USEFUL_FIRST", "Полезные"},
            {"POSITIVE_FIRST", "Положительные"}, {"NEGATIVE_FIRST", "Отрицательные"}};

    /** Достаёт body из конверта {code, message, body}. */
    private static JSONObject body(String text) throws IOException {
        try {
            JSONObject o = new JSONObject(text);
            String code = Models.str(o, "code");
            JSONObject b = o.optJSONObject("body");
            if (!"OK".equals(code) || b == null) {
                String msg = Models.str(o, "message");
                throw new IOException(msg.isEmpty() ? "RuStore ответил: " + (code.isEmpty() ? "пустой ответ" : code) : msg);
            }
            return b;
        } catch (JSONException e) {
            throw new IOException("Непонятный ответ сервера");
        }
    }

    static Models.Page<Models.Brief> search(String q, int page, int size) throws IOException {
        String path = "applicationData/apps?pageNumber=" + page + "&pageSize=" + size + "&query=" + enc(q) + "&buyeruid=%20";
        JSONObject b = body(Http.apiGet(path));
        Models.Page<Models.Brief> p = new Models.Page<>();
        readPage(b, p);
        JSONArray a = b.optJSONArray("content");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) p.items.add(Models.Brief.from(o));
        }
        return p;
    }

    static Models.Info info(String pkg) throws IOException {
        return Models.Info.from(body(Http.apiGet("applicationData/overallInfo/" + enc(pkg))));
    }

    static Models.Page<Models.Version> versions(long appId, int page) throws IOException {
        JSONObject b = body(Http.apiGet("applicationData/allAppVersionWhatsNew/" + appId
                + "?pageNumber=" + page + "&pageSize=30"));
        Models.Page<Models.Version> p = new Models.Page<>();
        readPage(b, p);
        JSONArray a = b.optJSONArray("content");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) p.items.add(Models.Version.from(o));
        }
        return p;
    }

    static Models.Page<Models.Comment> comments(String pkg, String sort, int page, int size) throws IOException {
        JSONObject b = body(Http.apiGet("comment/comment?packageName=" + enc(pkg) + "&sortBy=" + sort
                + "&pageNumber=" + page + "&pageSize=" + size));
        Models.Page<Models.Comment> p = new Models.Page<>();
        readPage(b, p);
        JSONArray a = b.optJSONArray("content");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) p.items.add(Models.Comment.from(o));
        }
        return p;
    }

    /**
     * Ссылки на файлы. Витринный эндпоинт v3 принимает профиль устройства и сам выбирает splits;
     * если он молчит — спрашиваем старый v2 с тем же телом.
     */
    static List<Models.Link> downloadLinks(long appId, boolean firstInstall) throws IOException {
        int dpi = App.inst.getResources().getDisplayMetrics().densityDpi;
        StringBuilder abis = new StringBuilder();
        String[] abisArr = Build.VERSION.SDK_INT >= 21 ? Build.SUPPORTED_ABIS : new String[]{Build.CPU_ABI, Build.CPU_ABI2};
        for (String a : abisArr) { if (a == null || a.isEmpty()) continue; if (abis.length() > 0) abis.append(','); abis.append('"').append(a).append('"'); }
        IOException err = null;
        // По умолчанию просим универсальный APK: он ставится на любое устройство и сохраняется одним файлом .apk.
        // Набор частей под архитектуру (splits) меньше по размеру, но у части приложений не устанавливается.
        if (Prefs.pkgMode() == 0) {
            try {
                List<Models.Link> l = fetchLinks(request(appId, firstInstall, dpi, abis, true));
                if (!l.isEmpty()) return l;
            } catch (IOException e) { err = e; }
        }
        try {
            List<Models.Link> l = fetchLinks(request(appId, firstInstall, dpi, abis, false));
            if (!l.isEmpty()) return l;
        } catch (IOException e) { if (err == null) err = e; }
        if (err != null) throw err;
        throw new IOException("RuStore не отдал ссылку на скачивание");
    }

    private static String request(long appId, boolean firstInstall, int dpi, StringBuilder abis, boolean withoutSplits) {
        return "{\"appId\":" + appId + ",\"firstInstall\":" + firstInstall + ",\"screenDensity\":" + dpi
                + ",\"sdkVersion\":" + Build.VERSION.SDK_INT + ",\"withoutSplits\":" + withoutSplits + ",\"supportedAbis\":[" + abis + "]}";
    }

    private static List<Models.Link> fetchLinks(String req) throws IOException {
        IOException err = null;
        try {
            List<Models.Link> l = parseLinks(Http.apiPost("v3/showcase/apps/download-link", req));
            if (!l.isEmpty()) return l;
        } catch (IOException e) { err = e; }
        try {
            List<Models.Link> l = parseLinks(Http.apiPost("applicationData/v2/download-link", req));
            if (!l.isEmpty()) return l;
        } catch (IOException e) { if (err == null) err = e; }
        if (err != null) throw err;
        return new ArrayList<>();
    }

    /** Гистограмма оценок: сколько пользователей поставили 1…5 звёзд. */
    static Models.RatingStats ratingStats(String pkg) throws IOException {
        JSONObject b = body(Http.apiGet("comment/findRating?packageName=" + enc(pkg)));
        Models.RatingStats r = new Models.RatingStats();
        JSONObject c = b.optJSONObject("ratings");
        if (c != null) {
            String[] k = {"amountOne", "amountTwo", "amountThree", "amountFour", "amountFive"};
            for (int i = 0; i < 5; i++) r.counts[i] = c.optInt(k[i]);
        }
        r.total = b.optInt("totalRatings");
        r.avg = b.optDouble("averageUserRating", 0);
        if (Double.isNaN(r.avg)) r.avg = 0;
        return r;
    }

    /** Пакетная проверка: из переданных приложений возвращает те, для которых есть новая версия. */
    static List<Models.Short> newApps(List<String> pkgs, List<Long> versions) throws IOException {
        try {
            JSONArray arr = new JSONArray();
            for (int i = 0; i < pkgs.size(); i++) {
                arr.put(new JSONObject().put("packageName", pkgs.get(i)).put("versionCode", versions.get(i)));
            }
            JSONObject b = body(Http.apiPost("applicationData/newApps", new JSONObject().put("content", arr).toString()));
            List<Models.Short> out = new ArrayList<>();
            JSONArray a = b.optJSONArray("content");
            if (a != null) for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null) out.add(Models.Short.from(o));
            }
            return out;
        } catch (JSONException e) { throw new IOException("Непонятный ответ сервера"); }
    }

    /** Краткие карточки по списку пакетов (иконка, последняя версия). Приложений, которых нет в каталоге, в ответе нет. */
    static List<Models.Short> storeApps(List<String> pkgs) throws IOException {
        try {
            String text = Http.apiPost("v2/showcase/store-app", new JSONObject().put("packageNames", new JSONArray(pkgs)).toString());
            List<Models.Short> out = new ArrayList<>();
            JSONArray a = text.trim().startsWith("[") ? new JSONArray(text) : null;
            if (a == null) {
                JSONObject o = new JSONObject(text);
                JSONObject b = o.optJSONObject("body");
                a = b != null ? b.optJSONArray("content") : o.optJSONArray("body");
            }
            if (a != null) for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null) out.add(Models.Short.from(o));
            }
            return out;
        } catch (JSONException e) { throw new IOException("Непонятный ответ сервера"); }
    }

    private static List<Models.Link> parseLinks(String text) throws IOException {
        List<Models.Link> out = new ArrayList<>();
        try {
            JSONObject o = new JSONObject(text);
            JSONArray a = o.optJSONArray("downloadUrls");
            if (a == null) {
                JSONObject b = o.optJSONObject("body");
                if (b != null) a = b.optJSONArray("downloadUrls");
            }
            if (a != null) for (int i = 0; i < a.length(); i++) {
                JSONObject u = a.optJSONObject(i);
                if (u == null || Models.str(u, "url").isEmpty()) continue;
                Models.Link l = new Models.Link();
                l.url = Models.str(u, "url"); l.size = u.optLong("size"); l.hash = Models.str(u, "hash");
                out.add(l);
            }
        } catch (JSONException e) { throw new IOException("Непонятный ответ сервера"); }
        return out;
    }

    private static void readPage(JSONObject b, Models.Page<?> p) {
        p.page = b.optInt("pageNumber"); p.totalPages = b.optInt("totalPages"); p.total = b.optInt("totalElements");
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }
}
