package app.vitrina;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Пакетная сверка установленных приложений с каталогом RuStore: 2 запроса на каждые 100 приложений. */
public class Updates {
    static class Item {
        Models.Info info;
        long installed;
        String installedName = "";
        String storeName = "";
    }

    private static class Inst {
        String pkg, name, verName, source;
        long code;
    }

    /** Источники установки, чьи приложения проверяем по умолчанию (подпись у них совпадает с каталогом). */
    private static final Set<String> MANUAL_INSTALLERS = new HashSet<>(Arrays.asList(
            "com.google.android.packageinstaller", "com.android.packageinstaller", "com.miui.packageinstaller",
            "com.samsung.android.packageinstaller"));

    /** 1 — магазины (RuStore, OpenStore, Витрина), 2 — установлено вручную, 4 — неизвестно и прочее. */
    static int groupOf(String src) {
        if (src.equals("ru.vk.store") || src.equals("app.vitrina") || src.startsWith("dev.mi6e4ka.openstore")) return 1;
        if (MANUAL_INSTALLERS.contains(src)) return 2;
        return 4;
    }

    /** Подробности обновлений (версия, размер, «что нового»), подгружаемые по одному запросу на приложение. Ключ: пакет:versionCode. */
    static final Map<String, Models.Info> details = new HashMap<>();
    static volatile boolean detailsLoading;

    static final List<Item> updates = new ArrayList<>();
    static final List<Item> current = new ArrayList<>();
    static final List<Item> skipped = new ArrayList<>();
    static volatile boolean scanning;
    static int total, done, found;
    static long lastScan;
    static String error;
    static Runnable listener;
    private static final List<Runnable> doneCallbacks = new ArrayList<>();

    private static void ping() {
        App.main.post(new Runnable() { @Override public void run() { if (listener != null) listener.run(); } });
    }

    static void scanIfStale(Context c) {
        if (!scanning && System.currentTimeMillis() - lastScan > 15 * 60 * 1000L) scan(c);
    }

    /** Запускает проверку (или присоединяется к уже идущей) и вызывает колбэк по её окончании в главном потоке. */
    static void scanThen(Context c, Runnable done) {
        doneCallbacks.add(done);
        scan(c);
    }

    static synchronized void scan(Context ignored) {
        if (scanning) return;
        scanning = true;
        total = 0; done = 0; found = 0; error = null;
        final Context c = App.inst;
        App.io.execute(new Runnable() {
            @Override public void run() {
                try {
                Http.forcedTv.set(Prefs.isTv());          // обновления — для типа этого устройства
                List<Inst> apps = installed(c);
                total = apps.size();
                ping();
                final List<Item> newUpdates = new ArrayList<>(), newCurrent = new ArrayList<>(), newSkipped = new ArrayList<>();
                final List<Item> newNotFound = new ArrayList<>();
                Throwable lastError = null;
                int okChunks = 0;
                for (int from = 0; from < apps.size(); from += 100) {
                    List<Inst> chunk = apps.subList(from, Math.min(apps.size(), from + 100));
                    List<String> pk = new ArrayList<>();
                    List<Long> vc = new ArrayList<>();
                    Map<String, Inst> byPkg = new HashMap<>();
                    for (Inst a : chunk) { pk.add(a.pkg); vc.add(a.code); byPkg.put(a.pkg, a); }

                    Map<String, Models.Short> updated = new HashMap<>(), details = new HashMap<>();
                    boolean ok = false;
                    try {
                        for (Models.Short s : Api.newApps(pk, vc)) updated.put(s.pkg, s);
                        ok = true;
                    } catch (Throwable t) { lastError = t; }
                    try {
                        for (Models.Short s : Api.storeApps(pk)) details.put(s.pkg, s);
                        ok = true;
                    } catch (Throwable t) { if (lastError == null) lastError = t; }
                    if (ok) okChunks++;

                    for (Inst a : chunk) {
                        Models.Short up = updated.get(a.pkg), det = details.get(a.pkg);
                        Models.Short src = up != null ? up : det;
                        if (src == null) {
                            if (ok) newNotFound.add(missing(a));       // каталог ответил, но такого пакета там нет
                            continue;
                        }
                        // новая версия — если код выше по любому из двух ответов: «есть обновление» (newApps) или карточка каталога
                        long latest = Math.max(up != null ? up.versionCode : 0, det != null ? det.versionCode : 0);
                        Item it = new Item();
                        it.installed = a.code;
                        it.installedName = a.verName;
                        Models.Info i = new Models.Info();
                        i.pkg = a.pkg;
                        i.appId = src.appId != 0 ? src.appId : (det != null ? det.appId : 0);
                        i.name = det != null && !det.name.isEmpty() ? det.name : (src.name.isEmpty() ? a.name : src.name);
                        i.icon = det != null ? det.icon : "";
                        i.versionCode = latest != 0 ? latest : src.versionCode;
                        it.info = i;
                        if ((up != null && up.versionCode == 0) || latest > a.code) {
                            if (Prefs.isIgnored(a.pkg, i.versionCode)) newSkipped.add(it); else newUpdates.add(it);
                        }
                        else if (det != null) newCurrent.add(it);
                    }
                    done += chunk.size();
                    found = newUpdates.size();
                    ping();
                }
                Comparator<Item> byName = new Comparator<Item>() {
                    @Override public int compare(Item a, Item b) { return a.info.name.compareToIgnoreCase(b.info.name); }
                };
                Collections.sort(newUpdates, byName);
                Collections.sort(newCurrent, byName);
                final String err = (!apps.isEmpty() && okChunks == 0 && lastError != null) ? Http.friendly(lastError) : null;
                App.main.post(new Runnable() {
                    @Override public void run() {
                        updates.clear(); updates.addAll(newUpdates);
                        current.clear(); current.addAll(newCurrent);
                        notFound.clear(); notFound.addAll(newNotFound);
                        maybe.clear();
                        if (err == null && !Prefs.fast()) checkVersionNames(new ArrayList<>(newCurrent));   // в быстром режиме не тратим до 60 лишних запросов
                        skipped.clear(); skipped.addAll(newSkipped);
                        error = err;
                        lastScan = System.currentTimeMillis();
                        scanning = false;
                        if (err == null) persist();
                        if (listener != null) listener.run();
                        List<Runnable> cbs = new ArrayList<>(doneCallbacks);
                        doneCallbacks.clear();
                        for (Runnable r : cbs) r.run();
                    }
                });
                } catch (Throwable fatal) { failScan(fatal); }
                finally { Http.forcedTv.remove(); }
            }
        });
    }

    /** Непредвиденный сбой внутри проверки: снимаем «идёт проверка» и зовём тех, кто её ждал (например, фоновое задание). */
    private static void failScan(final Throwable t) {
        App.main.post(new Runnable() {
            @Override public void run() {
                error = Http.friendly(t);
                scanning = false;
                lastScan = System.currentTimeMillis();
                if (listener != null) listener.run();
                List<Runnable> cbs = new ArrayList<>(doneCallbacks);
                doneCallbacks.clear();
                for (Runnable r : cbs) r.run();
            }
        });
    }

    /** Установленные приложения, которых в каталоге RuStore нет. */
    static final List<Item> notFound = new ArrayList<>();
    /** Код версии в RuStore не выше установленного, но номер версии новее (другая нумерация сборок). */
    static final List<Item> maybe = new ArrayList<>();

    private static final java.util.Map<String, String> nameCache = new java.util.concurrent.ConcurrentHashMap<>();

    private static Item missing(Inst a) {
        Item it = new Item();
        it.installed = a.code;
        it.installedName = a.verName;
        Models.Info i = new Models.Info();
        i.pkg = a.pkg;
        i.name = a.name;
        it.info = i;
        return it;
    }

    /**
     * Второй проход (после показа результатов): сравнивает номера версий у приложений без обновления по коду.
     * Такие приложения (например, собранные под другой нумерацией) попадают в раздел «Возможно, есть новая версия».
     */
    private static void checkVersionNames(final List<Item> items) {
        final int scanMark = ++nameCheckSeq;
        App.io.execute(new Runnable() {
            @Override public void run() {
                final List<Item> found = new ArrayList<>();
                int asked = 0;
                for (Item it : items) {
                    if (scanMark != nameCheckSeq) return;          // пошла новая проверка — эта уже не нужна
                    String key = it.info.pkg + ":" + it.info.versionCode;
                    String store = nameCache.get(key);
                    if (store == null) {
                        if (asked >= 60) continue;                 // не больше 60 карточек за проверку
                        asked++;
                        Http.forcedTv.set(Prefs.isTv());
                        try { store = Api.info(it.info.pkg).versionName; nameCache.put(key, store); }
                        catch (Throwable t) { continue; }
                        finally { Http.forcedTv.remove(); }
                    }
                    if (UpdateMath.isNewer(store, it.installedName)) {
                        Item m = new Item();
                        m.installed = it.installed;
                        m.installedName = it.installedName;
                        m.info = it.info;
                        m.storeName = store;
                        found.add(m);
                    }
                }
                App.main.post(new Runnable() {
                    @Override public void run() {
                        if (scanMark != nameCheckSeq) return;
                        maybe.clear();
                        maybe.addAll(found);
                        persist();                              // «Возможно, есть новая версия» тоже переживёт перезапуск
                        if (listener != null) listener.run();
                    }
                });
            }
        });
    }
    private static volatile int nameCheckSeq;

    private static List<Inst> installed(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> seen = new HashSet<>();
        List<Inst> out = new ArrayList<>();
        int mask = Prefs.updSources();
        Set<String> black = Prefs.blacklist();
        for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
            ApplicationInfo ai = ri.activityInfo.applicationInfo;
            boolean system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
            if (system || ai.packageName.equals(c.getPackageName()) || !seen.add(ai.packageName)) continue;
            if (black.contains(ai.packageName)) continue;      // чёрный список: приложение не проверяется совсем
            String src = source(pm, ai.packageName);
            int grp = groupOf(src);
            if ((grp & mask) == 0) continue;
            // установлено из RuStore/Витрины/OpenStore — значит, подпись совпадает с каталогом: старая пометка о конфликте больше не верна
            if (grp == 1 && Prefs.isConflict(ai.packageName)) Prefs.setConflict(ai.packageName, false);
            try {
                PackageInfo pi = pm.getPackageInfo(ai.packageName, 0);
                Inst a = new Inst();
                a.pkg = ai.packageName;
                a.name = String.valueOf(pm.getApplicationLabel(ai));
                a.verName = pi.versionName == null ? "" : pi.versionName;
                a.code = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
                a.source = src;
                out.add(a);
            } catch (Exception ignored) { }
        }
        return out;
    }

    static String source(PackageManager pm, String pkg) {
        String s = null;
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                android.content.pm.InstallSourceInfo i = pm.getInstallSourceInfo(pkg);
                String init = i.getInitiatingPackageName();
                // Установка через системный установщик, начатая из магазина, всё равно «магазинная»
                if (init != null && groupOf(init) == 1) return init;
                s = i.getInstallingPackageName();
            } else {
                s = pm.getInstallerPackageName(pkg);
            }
        } catch (Exception ignored) { }
        return s == null ? "null" : s;
    }

    /** Читаемое название источника, из которого установлено приложение. */
    static String sourceName(String src) {
        if (src == null || src.equals("null")) return "Неизвестно (ADB или другое)";
        if (src.equals("ru.vk.store")) return "RuStore";
        if (src.equals("app.vitrina")) return "Витрина";
        if (src.startsWith("dev.mi6e4ka.openstore")) return "OpenStore";
        if (src.equals("com.android.vending")) return "Google Play";
        if (src.equals("com.huawei.appmarket")) return "AppGallery";
        if (src.equals("org.fdroid.fdroid")) return "F-Droid";
        if (src.equals("com.aurora.store")) return "Aurora Store";
        if (MANUAL_INSTALLERS.contains(src)) return "Вручную (APK-файл)";
        return src;
    }

    static void removeUpdated(String pkg) {
        for (int i = updates.size() - 1; i >= 0; i--) if (updates.get(i).info.pkg.equals(pkg)) updates.remove(i);
        persist();
    }

    // ---------- результаты проверки запоминаются между запусками ----------
    private static final String CACHE_FILE = "updates_cache.json";
    private static boolean restored;
    private static final java.util.concurrent.atomic.AtomicInteger persistSeq = new java.util.concurrent.atomic.AtomicInteger();
    private static final Object persistLock = new Object();

    private static org.json.JSONArray itemsJson(List<Item> l) throws org.json.JSONException {
        org.json.JSONArray a = new org.json.JSONArray();
        for (Item it : l) {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("p", it.info.pkg); o.put("a", it.info.appId); o.put("n", it.info.name); o.put("ic", it.info.icon);
            o.put("v", it.info.versionCode); o.put("w", it.info.whatsNew); o.put("ins", it.installed); o.put("insn", it.installedName);
            o.put("sn", it.storeName);
            a.put(o);
        }
        return a;
    }

    /** Сохраняет текущие списки в файл (в фоне). Вызывать из главного потока. */
    static void persist() {
        if (App.inst == null || lastScan == 0) return;
        final String json;
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("t", lastScan); o.put("total", total);
            o.put("u", itemsJson(updates)); o.put("c", itemsJson(current)); o.put("s", itemsJson(skipped));
            o.put("m", itemsJson(maybe)); o.put("n", itemsJson(notFound));
            json = o.toString();
        } catch (Throwable t) { return; }
        final java.io.File f = new java.io.File(App.inst.getFilesDir(), CACHE_FILE);
        final int my = persistSeq.incrementAndGet();
        App.io.execute(new Runnable() {
            @Override public void run() {
                synchronized (persistLock) {
                    if (my != persistSeq.get()) return;         // уже есть более свежая версия — эту не пишем
                    java.io.File tmp = new java.io.File(f.getPath() + ".tmp");
                    try (java.io.FileOutputStream os = new java.io.FileOutputStream(tmp)) { os.write(json.getBytes("UTF-8")); }
                    catch (Throwable t) { tmp.delete(); return; }
                    if (!tmp.renameTo(f)) tmp.delete();
                }
            }
        });
    }

    private static void readItems(Context c, org.json.JSONArray a, Set<String> black, boolean checkVersion, List<Item> out, List<Item> toCurrent) {
        if (a == null) return;
        for (int i = 0; i < a.length(); i++) {
            org.json.JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            String pkg = o.optString("p");
            if (pkg.isEmpty() || black.contains(pkg)) continue;
            long ins = Util.installedVersion(c, pkg);
            if (ins < 0) continue;                                   // приложение удалили
            Item it = new Item();
            Models.Info n = new Models.Info();
            n.pkg = pkg; n.appId = o.optLong("a"); n.name = o.optString("n"); n.icon = o.optString("ic");
            n.versionCode = o.optLong("v"); n.whatsNew = o.optString("w");
            it.info = n; it.installed = ins; it.installedName = Util.installedVersionName(c, pkg);
            it.storeName = o.optString("sn");
            if (checkVersion && n.versionCode > 0 && ins >= n.versionCode) toCurrent.add(it); else out.add(it);
        }
    }

    /** Поднимает сохранённые результаты прошлой проверки, сверяя их с тем, что установлено сейчас. */
    static synchronized void restore(Context c) {
        if (restored) return;
        restored = true;
        try {
            java.io.File f = new java.io.File(c.getFilesDir(), CACHE_FILE);
            if (!f.isFile()) return;
            byte[] b = new byte[(int) f.length()];
            try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
                int off = 0, n;
                while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
            }
            org.json.JSONObject o = new org.json.JSONObject(new String(b, "UTF-8"));
            Set<String> black = Prefs.blacklist();
            List<Item> u = new ArrayList<>(), cu = new ArrayList<>(), sk = new ArrayList<>(), moved = new ArrayList<>();
            List<Item> mb = new ArrayList<>(), nf = new ArrayList<>();
            readItems(c, o.optJSONArray("u"), black, true, u, moved);
            readItems(c, o.optJSONArray("c"), black, false, cu, moved);
            readItems(c, o.optJSONArray("s"), black, false, sk, moved);
            readItems(c, o.optJSONArray("m"), black, false, mb, new ArrayList<Item>());
            readItems(c, o.optJSONArray("n"), black, false, nf, new ArrayList<Item>());
            cu.addAll(moved);
            updates.clear(); updates.addAll(u);
            current.clear(); current.addAll(cu);
            skipped.clear(); skipped.addAll(sk);
            maybe.clear(); maybe.addAll(mb);
            notFound.clear(); notFound.addAll(nf);
            total = o.optInt("total");
            lastScan = o.optLong("t");
        } catch (Throwable ignored) { }
    }

    /** Убирает пакет из всех списков (например, когда пользователь выбрал «Больше не проверять»). */
    static void removeFromLists(String pkg) {
        removeFrom(updates, pkg);
        removeFrom(current, pkg);
        removeFrom(skipped, pkg);
        removeFrom(maybe, pkg);
        removeFrom(notFound, pkg);
        persist();
    }

    private static void removeFrom(List<Item> l, String pkg) {
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).info.pkg.equals(pkg)) l.remove(i);
    }

    /** Убирает из списков приложения, которые больше не установлены. Вызывать из главного потока. */
    static void pruneUninstalled(Context c) {
        boolean changed = false;
        changed |= prune(updates, c);
        changed |= prune(current, c);
        changed |= prune(skipped, c);
        changed |= prune(maybe, c);
        changed |= prune(notFound, c);
        if (changed) persist();
    }

    private static boolean prune(List<Item> l, Context c) {
        boolean changed = false;
        for (int i = l.size() - 1; i >= 0; i--) {
            if (Util.installedVersion(c, l.get(i).info.pkg) < 0) { l.remove(i); changed = true; }
        }
        return changed;
    }
}
