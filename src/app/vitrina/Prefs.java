package app.vitrina;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;

public class Prefs {
    static SharedPreferences sp;
    static void init(Context c) { sp = c.getSharedPreferences("vitrina", Context.MODE_PRIVATE); }

    /** Ключи настроек по типам: один список для резервной копии (Backup), сброса (resetSettings) и экрана настроек. */
    static final String[] BOOL_KEYS = {"auto", "wifi_only", "tv", "check_start", "hist_on", "amoled", "show_recent", "show_favs", "two_rows",
            "home_full", "search_bottom", "home_daily", "fast"};
    static final String[] INT_KEYS = {"theme", "style", "accent", "installer", "upd_src", "bg_hours", "img_mb", "start_tab", "saver",
            "apk_keep_h", "shelves", "split_save", "pkg_mode", "dl_threads", "dl_parallel", "catalog"};

    // 0 = как в системе, 1 = светлая, 2 = тёмная
    static int theme() { return sp.getInt("theme", 0); }
    static void setTheme(int v) { sp.edit().putInt("theme", v).apply(); }

    /** Стиль оформления: 0 — современный, 1 — ретро в духе Android 4 (Holo). Пока не выбран — на Android 4.x ретро, на новых современный. */
    static int style() {
        if (sp.contains("style")) return sp.getInt("style", 0) == 1 ? 1 : 0;
        return android.os.Build.VERSION.SDK_INT < 21 ? 1 : 0;
    }
    static void setStyle(int v) { sp.edit().putInt("style", v == 1 ? 1 : 0).apply(); }

    /** Быстрый режим: меньше фоновых запросов, без анимаций, облегчённые полки. На Android 4.x включён по умолчанию. */
    static boolean fast() { return sp.getBoolean("fast", android.os.Build.VERSION.SDK_INT < 21); }
    static void setFast(boolean v) { sp.edit().putBoolean("fast", v).apply(); }

    static int accent() { return sp.getInt("accent", 0); }
    static void setAccent(int v) { sp.edit().putInt("accent", v).apply(); }

    static boolean autoInstall() { return sp.getBoolean("auto", true); }
    static void setAutoInstall(boolean v) { sp.edit().putBoolean("auto", v).apply(); }

    static boolean saveHistory() { return sp.getBoolean("hist_on", true); }
    static void setSaveHistory(boolean v) { sp.edit().putBoolean("hist_on", v).apply(); }

    /** Каталог ТВ: уходит в RuStore заголовком deviceType. Пока пользователь не выбирал — по режиму интерфейса. */
    static boolean tv() {
        if (sp.contains("tv")) return sp.getBoolean("tv", false);
        int old = sp.getInt("catalog", -1);                 // переключатель из 1.2.7
        return old == -1 ? isTv() : old >= 1;
    }
    static void setTv(boolean v) { sp.edit().putBoolean("tv", v).apply(); }

    /** Установщик: 0 — сессия, 1 — Intent, 2 — root (без подтверждения). На Android 4.x сессий нет — там Intent. */
    static int installerMode() {
        int v = sp.getInt("installer", 0);
        if (v < 0 || v > 2) v = 0;
        if (v == 0 && android.os.Build.VERSION.SDK_INT < 21) v = 1;
        return v;
    }
    static void setInstallerMode(int v) { sp.edit().putInt("installer", v).apply(); }

    /** Маска источников для проверки обновлений: 1 — магазины, 2 — вручную, 4 — прочие. */
    static int updSources() {
        if (!sp.contains("upd_src")) return sp.getBoolean("upd_all", false) ? 7 : 3;
        int m = sp.getInt("upd_src", 3) & 7;
        return m == 0 ? 3 : m;
    }
    static void setUpdSources(int m) { sp.edit().putInt("upd_src", m == 0 ? 1 : m).apply(); }

    static boolean updatesAllSources() { return sp.getBoolean("upd_all", false); }
    static void setUpdatesAllSources(boolean v) { sp.edit().putBoolean("upd_all", v).apply(); }

    static boolean amoled() { return sp.getBoolean("amoled", false); }
    static void setAmoled(boolean v) { sp.edit().putBoolean("amoled", v).apply(); }

    static boolean wifiOnly() { return sp.getBoolean("wifi_only", false); }
    static void setWifiOnly(boolean v) { sp.edit().putBoolean("wifi_only", v).apply(); }

    static boolean checkOnStart() { return sp.getBoolean("check_start", true); }
    static void setCheckOnStart(boolean v) { sp.edit().putBoolean("check_start", v).apply(); }

    static String lastSeenVersion() { return sp.getString("seen_ver", ""); }
    static void setLastSeenVersion(String v) { sp.edit().putString("seen_ver", v).apply(); }

    /** Сбрасывает настройки внешнего вида, загрузки, каталога и главной. История поиска и сетевая сессия не затрагиваются. */
    static void resetSettings() {
        SharedPreferences.Editor e = sp.edit();
        for (String k : BOOL_KEYS) e.remove(k);
        for (String k : INT_KEYS) e.remove(k);
        e.remove("upd_all").remove("home_bump").apply();   // upd_all — старый ключ 1.2.x, home_bump — счётчик «Подборки дня»
    }

    /** Приложения, обновление которых упало из-за другой подписи установленной версии (STATUS_FAILURE_CONFLICT). */
    private static java.util.Set<String> conflictsSet() {
        java.util.Set<String> s = new java.util.HashSet<>();
        for (String x : sp.getString("conflicts", "").split(",")) if (!x.isEmpty()) s.add(x);
        return s;
    }
    static boolean isConflict(String pkg) { return conflictsSet().contains(pkg); }
    static void setConflict(String pkg, boolean on) {
        java.util.Set<String> s = conflictsSet();
        if (on) s.add(pkg); else s.remove(pkg);
        sp.edit().putString("conflicts", android.text.TextUtils.join(",", s)).apply();
    }

    /** Период фоновой проверки обновлений в часах; 0 — выключено. */
    static int bgHours() { return sp.getInt("bg_hours", 12); }
    static void setBgHours(int h) { sp.edit().putInt("bg_hours", h).apply(); }

    static String notified() { return sp.getString("notified", ""); }
    static void setNotified(String s) { sp.edit().putString("notified", s).apply(); }

    private static java.util.Set<String> ignoredSet() {
        java.util.Set<String> s = new java.util.HashSet<>();
        for (String x : sp.getString("ignored", "").split(",")) if (!x.isEmpty()) s.add(x);
        return s;
    }
    /** Пропущена конкретная версия либо приложение целиком (запись «пакет:*»). */
    static boolean isIgnored(String pkg, long code) {
        java.util.Set<String> s = ignoredSet();
        return s.contains(pkg + ":" + code) || s.contains(pkg + ":*");
    }
    /** Единый чёрный список: приложения, которые вообще не проверяются на обновления (записи «пакет:*»). */
    static java.util.Set<String> blacklist() {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (String x : ignoredSet()) if (x.endsWith(":*")) out.add(x.substring(0, x.length() - 2));
        return out;
    }
    static boolean isBlacklisted(String pkg) { return ignoredSet().contains(pkg + ":*"); }
    static void setBlacklisted(String pkg, boolean on) {
        java.util.Set<String> s = ignoredSet();
        if (on) s.add(pkg + ":*"); else s.remove(pkg + ":*");
        sp.edit().putString("ignored", android.text.TextUtils.join(",", s)).apply();
    }
    /** Больше не проверять обновления этого приложения. */
    static void ignoreApp(String pkg) { setBlacklisted(pkg, true); }
    static void ignore(String pkg, long code) {
        java.util.Set<String> s = ignoredSet();
        s.add(pkg + ":" + code);
        sp.edit().putString("ignored", android.text.TextUtils.join(",", s)).apply();
    }
    static void clearIgnored() { sp.edit().remove("ignored").apply(); }
    /** Снимает пропуски отдельных версий; чёрный список приложений остаётся. */
    static void clearSkippedVersions() {
        java.util.Set<String> s = ignoredSet();
        for (java.util.Iterator<String> it = s.iterator(); it.hasNext();) if (!it.next().endsWith(":*")) it.remove();
        sp.edit().putString("ignored", android.text.TextUtils.join(",", s)).apply();
    }
    static void clearBlacklist() {
        java.util.Set<String> s = ignoredSet();
        for (java.util.Iterator<String> it = s.iterator(); it.hasNext();) if (it.next().endsWith(":*")) it.remove();
        sp.edit().putString("ignored", android.text.TextUtils.join(",", s)).apply();
    }

    /** Лимит дискового кеша картинок, МБ. */
    static int imgCacheMb() { int v = sp.getInt("img_mb", 50); return v < 10 || v > 4000 ? 50 : v; }
    static void setImgCacheMb(int v) { sp.edit().putInt("img_mb", v).apply(); }

    static boolean showRecent() { return sp.getBoolean("show_recent", true); }
    static void setShowRecent(boolean v) { sp.edit().putBoolean("show_recent", v).apply(); }
    static boolean showFavs() { return sp.getBoolean("show_favs", true); }
    static void setShowFavs(boolean v) { sp.edit().putBoolean("show_favs", v).apply(); }
    static boolean twoRows() { return sp.getBoolean("two_rows", true); }
    static void setTwoRows(boolean v) { sp.edit().putBoolean("two_rows", v).apply(); }

    /** Вкладка при запуске: -1 — та, что была открыта в прошлый раз; 0 — Главная; 1 — Обновления; 2 — Настройки. */
    static int startTab() { int v = sp.getInt("start_tab", -1); return v < -1 || v > 2 ? -1 : v; }

    /** Экономия трафика: 0 — никогда, 1 — в платных сетях, 2 — всегда. */
    static int dataSaver() { int v = sp.getInt("saver", 0); return v < 0 || v > 2 ? 0 : v; }
    static void setDataSaver(int v) { sp.edit().putInt("saver", v).apply(); }

    /** Сколько часов хранить скачанные APK в кеше Витрины; 0 — не хранить после установки. */
    static int apkKeepHours() { return sp.getInt("apk_keep_h", 24); }
    static void setApkKeepHours(int h) { sp.edit().putInt("apk_keep_h", h).apply(); }

    /** Интерфейс: -1 — ещё не выбран, 0 — смартфон, 1 — телевизор (пульт). Это свойство устройства, в копию настроек не входит. */
    static int deviceMode() { return sp.getInt("device_mode", -1); }
    static boolean isTv() { return deviceMode() == 1; }
    static void setDeviceMode(int m) { sp.edit().putInt("device_mode", m).apply(); }

    static boolean catalogTv() { return tv(); }

    /** «Подборка дня»: темы и состав полок меняются каждый день и по кнопке обновления. */
    static boolean homeDaily() { return sp.getBoolean("home_daily", true); }
    static void setHomeDaily(boolean b) { sp.edit().putBoolean("home_daily", b).apply(); }
    static long homeSeed() { return System.currentTimeMillis() / 86_400_000L * 1000 + sp.getInt("home_bump", 0); }
    static void bumpHome() { sp.edit().putInt("home_bump", sp.getInt("home_bump", 0) + 1).apply(); }

    /** Строка поиска у нижнего края экрана (под большим пальцем); на ТВ не используется. */
    static boolean searchBottom() { return !isTv() && sp.getBoolean("search_bottom", false); }
    static void setSearchBottom(boolean b) { sp.edit().putBoolean("search_bottom", b).apply(); }

    /** Главная страница: true — с категориями и полками, false — только поиск. */
    static boolean homeFull() { return sp.getBoolean("home_full", true); }
    static void setHomeFull(boolean b) { sp.edit().putBoolean("home_full", b).apply(); }

    /** Биты полок главной по умолчанию (порядок — HomeScreen.SHELVES): прежние семь полок плюс нейросети, покупки, образование и госуслуги. */
    static final int DEFAULT_SHELVES_MASK = (1 << 0) | (1 << 2) | (1 << 3) | (1 << 4) | (1 << 5) | (1 << 6) | (1 << 7)
            | (1 << 8) | (1 << 9) | (1 << 11) | (1 << 15);

    /** Какие полки показывать на главной (битовая маска по номерам в HomeScreen.SHELVES). */
    static int shelfMask() { return sp.getInt("shelves", DEFAULT_SHELVES_MASK); }
    static void setShelfMask(int m) { sp.edit().putInt("shelves", m).apply(); }

    /** Что сохранено в «Загрузки»: имя файла -> пакет, значок и название (чтобы в списке показать значок приложения). */
    static void rememberSaved(java.util.List<String> names, String pkg, String icon, String label) {
        try {
            org.json.JSONArray old = new org.json.JSONArray(sp.getString("saved_meta", "[]"));
            org.json.JSONArray out = new org.json.JSONArray();
            int from = Math.max(0, old.length() - 150);
            for (int i = from; i < old.length(); i++) out.put(old.get(i));
            for (String n : names) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("f", n); o.put("p", pkg); o.put("i", icon == null ? "" : icon); o.put("l", label == null ? "" : label);
                out.put(o);
            }
            sp.edit().putString("saved_meta", out.toString()).apply();
        } catch (Throwable ignored) { }
    }

    /** Имена файлов, которые Витрина сохраняла в «Загрузки» для этого пакета. */
    static java.util.List<String> savedNamesFor(String pkg) {
        java.util.List<String> out = new java.util.ArrayList<>();
        try {
            org.json.JSONArray a = new org.json.JSONArray(sp.getString("saved_meta", "[]"));
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject o = a.optJSONObject(i);
                if (o != null && pkg.equals(o.optString("p"))) out.add(o.optString("f"));
            }
        } catch (Throwable ignored) { }
        return out;
    }

    /** Данные о сохранённом файле или null: {p: пакет, i: ссылка на значок, l: название}. */
    static org.json.JSONObject savedMeta(String fileName) {
        try {
            org.json.JSONArray a = new org.json.JSONArray(sp.getString("saved_meta", "[]"));
            for (int i = a.length() - 1; i >= 0; i--) {
                org.json.JSONObject o = a.optJSONObject(i);
                if (o != null && fileName.equals(o.optString("f"))) return o;
            }
        } catch (Throwable ignored) { }
        return null;
    }

    /** Сколько приложений скачивается одновременно: 1, 2 (по умолчанию) или 3. */
    static int dlParallel() { int v = sp.getInt("dl_parallel", 2); return v < 1 || v > 3 ? 2 : v; }
    static void setDlParallel(int v) { sp.edit().putInt("dl_parallel", v).apply(); }

    /** Сколько параллельных соединений использовать при скачивании файла: 1, 2, 4 (по умолчанию) или 8. */
    static int dlThreads() { int v = sp.getInt("dl_threads", 4); return v == 1 || v == 2 || v == 8 ? v : 4; }
    static void setDlThreads(int v) { sp.edit().putInt("dl_threads", v).apply(); }

    /** Тип скачиваемого пакета: 0 (по умолчанию) — универсальный APK, 1 — набор частей под архитектуру и экран (splits). */
    static int pkgMode() { return android.os.Build.VERSION.SDK_INT < 21 ? 0 : (sp.getInt("pkg_mode", 0) == 1 ? 1 : 0); }   // splits — только с Android 5.0
    static void setPkgMode(int v) { sp.edit().putInt("pkg_mode", v).apply(); }

    /** Как сохранять в «Загрузки» приложение из нескольких APK: 1 (по умолчанию) — отдельными .apk, 0 — одним файлом .apks. */
    static int splitSave() { return sp.getInt("split_save", 1); }
    static void setSplitSave(int v) { sp.edit().putInt("split_save", v).apply(); }
    static void setStartTab(int v) { sp.edit().putInt("start_tab", v).apply(); }
    static int lastTab() { return sp.getInt("tab", 0); }
    static void setLastTab(int v) { sp.edit().putInt("tab", v).apply(); }

    static List<String> history() {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp.getString("hist", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(a.getString(i));
        } catch (Exception ignored) { }
        return out;
    }

    private static void saveList(List<String> l) {
        sp.edit().putString("hist", new JSONArray(l).toString()).apply();
    }

    static void addHistory(String q) {
        q = q.trim();
        if (q.isEmpty() || !saveHistory()) return;
        List<String> l = history();
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).equalsIgnoreCase(q)) l.remove(i);
        l.add(0, q);
        while (l.size() > 30) l.remove(l.size() - 1);
        saveList(l);
    }

    static void removeHistory(String q) {
        List<String> l = history();
        l.remove(q);
        saveList(l);
    }

    static void clearHistory() { saveList(new ArrayList<String>()); }
}
