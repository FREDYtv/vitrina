package app.vitrina;

import android.app.AlertDialog;
import android.content.ContentUris;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * «Файлы загрузок»: скачанные, но не установленные пакеты (кеш Витрины) и APK, которые вы сохранили в «Загрузки».
 * Из списка их можно установить, отправить в другое приложение или удалить.
 */
public class DownloadsScreen extends Screen implements Installs.Listener {
    private LinearLayout list;
    private boolean alive = true;
    private int gen;

    /** Пакет в кеше Витрины. */
    static class Cached {
        String pkg, label = "", version = "";
        long size, date;
        Drawable icon;
        boolean valid;
        List<File> files = new ArrayList<>();
    }

    /** Файл в «Загрузки», сохранённый Витриной. */
    static class Saved {
        Uri uri;
        String name, path;
        long size, date;
    }

    @Override View build(Context c) {
        LinearLayout root = UI.col(c);
        root.addView(Comp.topBar(c, "Файлы загрузок", new Runnable() { @Override public void run() { host.pop(); } }));
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        list = UI.col(c);
        list.setPadding(UI.dp(16), 0, UI.dp(16), UI.dp(24));
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        refresh();
        return root;
    }

    @Override void onShow() { Installs.add(this); refresh(); }
    @Override void onHide() { Installs.remove(this); }
    @Override void onDestroy() { alive = false; Installs.remove(this); }
    @Override public void onChange(String pkg, Installs.St st) {
        // прогресс загрузки приходит несколько раз в секунду — на него список не перечитываем
        if (alive && st.kind != Installs.DOWNLOADING && st.kind != Installs.PREPARING) refresh();
    }

    // ---------- загрузка списков (в фоне) ----------

    private void refresh() {
        final int g = ++gen;
        App.io.execute(new Runnable() {
            @Override public void run() {
                final List<Cached> cached = scanCache();
                final List<Saved> saved = scanSaved();
                App.main.post(new Runnable() {
                    @Override public void run() { if (alive && g == gen) render(cached, saved); }
                });
            }
        });
    }

    private List<Cached> scanCache() {
        List<Cached> out = new ArrayList<>();
        File[] dirs = new File(ctx.getCacheDir(), "packages").listFiles();
        if (dirs == null) return out;
        PackageManager pm = ctx.getPackageManager();
        for (File d : dirs) {
            if (!d.isDirectory()) continue;
            Cached c = new Cached();
            c.pkg = d.getName();
            c.size = Util.dirSize(d);
            c.date = d.lastModified();
            c.files = Installer.listFiles(ctx, c.pkg);
            if (c.size <= 0 && c.files.isEmpty()) continue;
            // основной APK — самый крупный из файлов, который система умеет разобрать (части загрузки .zip разбору не поддаются)
            List<File> bySize = new ArrayList<>(c.files);
            Collections.sort(bySize, new Comparator<File>() {
                @Override public int compare(File a, File b) { return Long.compare(b.length(), a.length()); }
            });
            for (File f : bySize) {
                try {
                    PackageInfo pi = pm.getPackageArchiveInfo(f.getAbsolutePath(), 0);
                    if (pi == null || pi.applicationInfo == null) continue;
                    ApplicationInfo ai = pi.applicationInfo;
                    ai.sourceDir = f.getAbsolutePath();
                    ai.publicSourceDir = f.getAbsolutePath();
                    c.valid = true;
                    c.label = String.valueOf(ai.loadLabel(pm));
                    c.version = pi.versionName == null ? "" : pi.versionName;
                    try { c.icon = ai.loadIcon(pm); } catch (Throwable ignored) { }
                    break;
                } catch (Throwable ignored) { }
            }
            out.add(c);
        }
        Collections.sort(out, new Comparator<Cached>() {
            @Override public int compare(Cached a, Cached b) { return Long.compare(b.date, a.date); }
        });
        return out;
    }

    private List<Saved> scanSaved() {
        List<Saved> out = new ArrayList<>();
        if (Build.VERSION.SDK_INT < 29) return out;
        try (Cursor q = ctx.getContentResolver().query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.DATA},
                MediaStore.MediaColumns.OWNER_PACKAGE_NAME + " = ?", new String[]{ctx.getPackageName()},
                MediaStore.MediaColumns.DATE_MODIFIED + " DESC")) {
            while (q != null && q.moveToNext()) {
                Saved s = new Saved();
                s.uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, q.getLong(0));
                s.name = q.getString(1);
                s.size = q.getLong(2);
                s.date = q.getLong(3) * 1000L;
                s.path = q.getString(4);
                out.add(s);
            }
        } catch (Throwable ignored) { }
        return out;
    }

    // ---------- отрисовка ----------

    private void render(List<Cached> cached, List<Saved> saved) {
        list.removeAllViews();
        if (cached.isEmpty() && saved.isEmpty()) {
            TextView t = UI.tv(ctx, "Здесь пока пусто.\nСкачанные, но не установленные приложения и сохранённые в «Загрузки» APK появятся в этом списке.", 15, T.text2, 0);
            t.setGravity(Gravity.CENTER);
            t.setLineSpacing(0, 1.15f);
            list.addView(t, UI.lp(UI.MATCH, UI.WRAP, 16, 80, 16, 0));
            return;
        }
        if (!cached.isEmpty()) {
            long total = 0;
            for (Cached c : cached) total += c.size;
            list.addView(sectionTitle("Скачано, не установлено · " + Util.size(total), "Удалить все", new Runnable() {
                @Override public void run() { confirmClear(); }
            }));
            for (Cached c : cached) list.addView(cachedCard(c), UI.lp(UI.MATCH, UI.WRAP, 0, 0, 0, 10));
            list.addView(UI.tv(ctx, "Файлы из этого списка Витрина удаляет сама через " + life() + ".", 12.5f, T.text2, 0), UI.lp(UI.WRAP, UI.WRAP, 4, 0, 4, 0));
        }
        if (!saved.isEmpty()) {
            final List<Saved> all = new ArrayList<>(saved);
            list.addView(sectionTitle("Сохранено в «Загрузки»", "Удалить все", new Runnable() {
                @Override public void run() { confirmDeleteAllSaved(all); }
            }));
            for (Saved s : saved) list.addView(savedCard(s), UI.lp(UI.MATCH, UI.WRAP, 0, 0, 0, 10));
        }
    }

    private static String life() {
        int h = Prefs.apkKeepHours();
        return h == 3 ? "3 часа" : h == 24 ? "сутки" : h == 168 ? "неделю" : "3 суток";
    }

    private View sectionTitle(String title, String action, Runnable onAction) {
        View v = Comp.sectionTitle(ctx, title, action, onAction);
        v.setPadding(UI.dp(4), UI.dp(16), UI.dp(0), UI.dp(8));
        return v;
    }

    private LinearLayout baseCard() {
        LinearLayout card = UI.col(ctx);
        card.setBackground(UI.shape(T.surface, 16));
        card.setPadding(UI.dp(14), UI.dp(12), UI.dp(14), UI.dp(12));
        return card;
    }

    private View cachedCard(final Cached c) {
        LinearLayout card = baseCard();
        LinearLayout head = UI.row(ctx);
        ImageView ic = UI.appIcon(ctx, 46, 11);
        if (c.icon != null) ic.setImageDrawable(c.icon);
        head.addView(ic);
        LinearLayout t = UI.col(ctx);
        t.addView(UI.line(ctx, c.valid ? c.label : "Незавершённая загрузка", 16, T.text, 1));
        String sub = c.valid
                ? (c.version.isEmpty() ? "" : "версия " + c.version + " · ") + Util.size(c.size) + (c.files.size() > 1 ? " · " + c.files.size() + " файла" : "")
                : Util.size(c.size) + " · " + c.pkg;
        t.addView(UI.line(ctx, sub, 13, T.text2, 0));
        t.addView(UI.line(ctx, date(c.date), 12.5f, T.text2, 0));
        head.addView(t, UI.lp(0, UI.WRAP, 12, 0, 0, 0));
        ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        card.addView(head);
        if (c.files.size() > 1) {      // приложение из нескольких частей (splits): показываем, из чего складывается размер
            StringBuilder fl = new StringBuilder();
            int shown = 0;
            for (File f : c.files) {
                if (shown++ == 6) { fl.append("\n… и ещё ").append(c.files.size() - 6); break; }
                if (fl.length() > 0) fl.append('\n');
                fl.append(f.getName()).append(" · ").append(Util.size(f.length()));
            }
            TextView ft = UI.tv(ctx, fl.toString(), 11.5f, T.text2, 0);
            card.addView(ft, UI.lp(UI.MATCH, UI.WRAP, 0, 8, 0, 0));
        }

        LinearLayout actions = UI.row(ctx);
        if (c.valid) {
            actions.addView(small("Установить", true, new Runnable() { @Override public void run() { installCached(c); } }));
            if (c.files.size() == 1) {
                actions.addView(small("Отправить", false, new Runnable() { @Override public void run() { shareCached(c); } }));
            }
        }
        actions.addView(small("Удалить", false, new Runnable() { @Override public void run() { deleteCached(c); } }));
        card.addView(actions, UI.lp(UI.MATCH, UI.WRAP, 0, 10, 0, 0));
        return card;
    }

    /** Значок приложения у сохранённого файла: из запомненных данных каталога, иначе из самого APK. */
    private void loadSavedIcon(final ImageView iv, final Saved s) {
        org.json.JSONObject meta = Prefs.savedMeta(s.name);
        if (meta != null && !meta.optString("i").isEmpty()) { Img.icon(iv, meta.optString("i")); return; }
        if (!s.name.toLowerCase(Locale.ROOT).endsWith(".apk") || s.path == null) return;
        final Context c = ctx;
        App.io.execute(new Runnable() {
            @Override public void run() {
                try {
                    android.content.pm.PackageManager pm = c.getPackageManager();
                    android.content.pm.PackageInfo pi = pm.getPackageArchiveInfo(s.path, 0);
                    if (pi == null || pi.applicationInfo == null) return;
                    pi.applicationInfo.sourceDir = s.path;
                    pi.applicationInfo.publicSourceDir = s.path;
                    final Drawable d = pi.applicationInfo.loadIcon(pm);
                    App.main.post(new Runnable() { @Override public void run() { if (alive && d != null) iv.setImageDrawable(d); } });
                } catch (Throwable ignored) { }
            }
        });
    }

    private View savedCard(final Saved s) {
        LinearLayout card = baseCard();
        LinearLayout head = UI.row(ctx);
        final ImageView ic = UI.appIcon(ctx, 46, 11);
        loadSavedIcon(ic, s);
        head.addView(ic);
        LinearLayout t = UI.col(ctx);
        t.addView(UI.tv(ctx, s.name, 15.5f, T.text, 1));
        t.addView(UI.tv(ctx, Util.size(s.size) + " · " + date(s.date), 13, T.text2, 0), UI.lp(UI.WRAP, UI.WRAP, 0, 2, 0, 0));
        head.addView(t, UI.lp(0, UI.WRAP, 12, 0, 0, 0));
        ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        card.addView(head);
        LinearLayout actions = UI.row(ctx);
        if (s.name.toLowerCase(Locale.ROOT).endsWith(".apk")) {
            actions.addView(small("Установить", true, new Runnable() { @Override public void run() { installSaved(s); } }));
        }
        actions.addView(small("Отправить", false, new Runnable() { @Override public void run() { shareSaved(s); } }));
        actions.addView(small("Удалить", false, new Runnable() { @Override public void run() { deleteSaved(s); } }));
        card.addView(actions, UI.lp(UI.MATCH, UI.WRAP, 0, 10, 0, 0));
        return card;
    }

    /** Небольшая кнопка действия; кнопки в строке делят ширину поровну. */
    private TextView small(String text, boolean primary, final Runnable click) {
        TextView t = UI.tv(ctx, text, 14, primary ? T.onAccent : T.accent, 1);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        UI.press(t, primary ? T.accent : T.accentSoft, 12);
        t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { click.run(); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, UI.dp(40), 1f);
        lp.rightMargin = UI.dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    private static String date(long ms) {
        return new SimpleDateFormat("d MMM yyyy, HH:mm", new Locale("ru")).format(new Date(ms));
    }

    // ---------- действия ----------

    private void installCached(Cached c) {
        if (!MainActivity.canInstall(ctx)) { MainActivity.askInstallPermission(host.activity()); return; }
        host.toast("Подготовка установки…");
        Installer.commitReady(ctx, c.pkg, c.label.isEmpty() ? c.pkg : c.label);
    }

    private void shareCached(Cached c) {
        Uri u = ApkProvider.uriFor(c.pkg, c.files.get(0));
        send(u);
    }

    private void deleteCached(final Cached c) {
        new AlertDialog.Builder(ctx).setTitle("Удалить файл?")
                .setMessage(c.label + (c.version.isEmpty() ? "" : " " + c.version) + " · " + Util.size(c.size)
                        + "\nЧтобы установить приложение, файл придётся скачать заново.")
                .setPositiveButton("Удалить", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { doDeleteCached(c); }
                }).setNegativeButton("Отмена", null).show();
    }

    private void doDeleteCached(final Cached c) {
        Installs.takeReady(c.pkg);
        if (Installs.get(c.pkg).kind == Installs.READY) Installs.set(c.pkg, new Installs.St(Installs.IDLE));
        final File dir = Installer.workDir(ctx, c.pkg);
        final long before = Util.dirSize(dir);
        App.io.execute(new Runnable() {
            @Override public void run() {
                Installer.deleteRec(dir);
                final boolean gone = !dir.exists();
                App.main.post(new Runnable() {
                    @Override public void run() {
                        if (!alive) return;
                        host.toast(gone ? "Удалено, освобождено " + Util.size(before) : "Не удалось удалить часть файлов");
                        refresh();
                    }
                });
            }
        });
    }

    private void confirmClear() {
        new AlertDialog.Builder(ctx).setTitle("Удалить все файлы из списка?")
                .setMessage("Скачанные, но не установленные приложения придётся загрузить заново. Сохранённые в «Загрузки» файлы останутся.")
                .setPositiveButton("Удалить", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        File[] dirs = new File(ctx.getCacheDir(), "packages").listFiles();
                        if (dirs != null) {
                            for (File f : dirs) {
                                Installs.takeReady(f.getName());
                                if (Installs.get(f.getName()).kind == Installs.READY) Installs.set(f.getName(), new Installs.St(Installs.IDLE));
                            }
                        }
                        Installer.deleteRec(new File(ctx.getCacheDir(), "packages"));
                        refresh();
                    }
                }).setNegativeButton("Отмена", null).show();
    }

    private void installSaved(Saved s) {
        if (!MainActivity.canInstall(ctx)) { MainActivity.askInstallPermission(host.activity()); return; }
        try {
            ctx.startActivity(new Intent(Intent.ACTION_INSTALL_PACKAGE)
                    .setDataAndType(s.uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true));
        } catch (Throwable t) {
            host.toast("Не удалось открыть установщик");
        }
    }

    private void shareSaved(Saved s) { send(s.uri); }

    private void send(Uri u) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND).setType("application/vnd.android.package-archive")
                    .putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            ctx.startActivity(Intent.createChooser(i, "Отправить файл").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable t) {
            host.toast("Нет приложения, которому можно отправить файл");
        }
    }

    private void confirmDeleteAllSaved(final List<Saved> all) {
        new AlertDialog.Builder(ctx).setTitle("Удалить все файлы?")
                .setMessage("Из «Загрузки» будут удалены файлы, сохранённые Витриной: " + all.size() + " шт. Это нельзя отменить.")
                .setPositiveButton("Удалить все", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        int n = 0;
                        for (Saved s : all) {
                            try {
                                if (ctx.getContentResolver().delete(s.uri, null, null) > 0) { n++; forgetSaved(s.name); }
                            } catch (Throwable ignored) { }
                        }
                        host.toast("Удалено: " + n + " из " + all.size());
                        refresh();
                    }
                }).setNegativeButton("Отмена", null).show();
    }

    /** Общий размер файлов, сохранённых Витриной в «Загрузки». */
    static long savedBytes(Context c) {
        if (android.os.Build.VERSION.SDK_INT < 29) return 0;
        long n = 0;
        try (android.database.Cursor q = c.getContentResolver().query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.MediaColumns.SIZE}, MediaStore.MediaColumns.OWNER_PACKAGE_NAME + " = ?",
                new String[]{c.getPackageName()}, null)) {
            while (q != null && q.moveToNext()) n += q.getLong(0);
        } catch (Throwable ignored) { }
        return n;
    }

    /** Имена файлов, которые Витрина сохранила в «Загрузки» и которые там ещё лежат. */
    static java.util.Set<String> savedNames(Context c) {
        java.util.Set<String> out = new java.util.HashSet<>();
        if (Build.VERSION.SDK_INT < 29) return out;
        try (Cursor q = c.getContentResolver().query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.MediaColumns.DISPLAY_NAME}, MediaStore.MediaColumns.OWNER_PACKAGE_NAME + " = ?",
                new String[]{c.getPackageName()}, null)) {
            while (q != null && q.moveToNext()) out.add(q.getString(0));
        } catch (Throwable ignored) { }
        return out;
    }

    /** Файл удалён из «Загрузок»: если страница приложения показывала «Сохранено», возвращаем обычное состояние. */
    private void forgetSaved(String fileName) {
        org.json.JSONObject m = Prefs.savedMeta(fileName);
        if (m == null) return;
        String pkg = m.optString("p");
        if (!pkg.isEmpty() && Installs.get(pkg).kind == Installs.SAVED) Installs.set(pkg, new Installs.St(Installs.IDLE));
    }

    private void deleteSaved(final Saved s) {
        new AlertDialog.Builder(ctx).setTitle("Удалить файл?").setMessage(s.name)
                .setPositiveButton("Удалить", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            ctx.getContentResolver().delete(s.uri, null, null);
                            forgetSaved(s.name);
                        } catch (Throwable t) {
                            host.toast("Файл не удалось удалить отсюда: удалите его в приложении «Файлы»");
                        }
                        refresh();
                    }
                }).setNegativeButton("Отмена", null).show();
    }
}
