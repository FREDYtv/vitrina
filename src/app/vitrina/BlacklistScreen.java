package app.vitrina;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * «Исключения из проверки»: единый чёрный список. Здесь отмечаются установленные приложения,
 * для которых Витрина не ищет обновления (они не попадают ни в список, ни в уведомления).
 * Туда же попадает «Больше не проверять это приложение» из вкладки «Обновления».
 */
public class BlacklistScreen extends Screen {
    private static class Row {
        String pkg, label, sub;
        Drawable icon;
        boolean installed;
    }

    private LinearLayout list;
    private TextView summary;
    private EditText et;
    private final List<Row> rows = new ArrayList<>();
    private boolean alive = true, loaded;

    @Override View build(Context c) {
        LinearLayout root = UI.col(c);
        root.addView(Comp.topBar(c, "Исключения из проверки", new Runnable() {
            @Override public void run() { Util.hideKeyboard(list); host.pop(); }
        }));

        summary = UI.tv(c, "Загружаем список приложений…", 13, T.text2, 0);
        root.addView(summary, UI.lp(UI.MATCH, UI.WRAP, 20, 0, 20, 8));

        LinearLayout field = UI.row(c);
        field.setBackground(UI.shape(T.surface2, 14));
        field.setPadding(UI.dp(14), 0, UI.dp(8), 0);
        field.addView(UI.icon(c, Icons.SEARCH, T.text2, 20));
        et = new EditText(c);
        et.setBackground(null);
        et.setHint("Фильтр по названию или пакету");
        et.setHintTextColor(T.text2);
        et.setTextColor(T.text);
        et.setTextSize(16 * App.uiScale);
        et.setSingleLine(true);
        et.setImeOptions(EditorInfo.IME_ACTION_DONE);
        et.setPadding(UI.dp(10), 0, UI.dp(6), 0);
        et.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void afterTextChanged(Editable e) { render(); }
        });
        field.addView(et, UI.weight(UI.MATCH, 1));
        root.addView(field, UI.lp(UI.MATCH, 48, 16, 0, 16, 8));

        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        list = UI.col(c);
        list.setPadding(UI.dp(16), 0, UI.dp(16), UI.dp(24));
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        load();
        return root;
    }

    @Override void onDestroy() { alive = false; }

    /** Читает установленные приложения в фоне: значки и подписи на сотнях приложений — не для главного потока. */
    private void load() {
        final Context c = ctx;
        App.io.execute(new Runnable() {
            @Override public void run() {
                final List<Row> out = new ArrayList<>();
                PackageManager pm = c.getPackageManager();
                Set<String> seen = new HashSet<>();
                Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
                    ApplicationInfo ai = ri.activityInfo.applicationInfo;
                    boolean system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
                    if (system || ai.packageName.equals(c.getPackageName()) || !seen.add(ai.packageName)) continue;
                    Row r = new Row();
                    r.pkg = ai.packageName;
                    r.label = String.valueOf(pm.getApplicationLabel(ai));
                    r.installed = true;
                    r.sub = "Установлено из: " + Updates.sourceName(Updates.source(pm, r.pkg));
                    try { r.icon = pm.getApplicationIcon(ai); } catch (Throwable ignored) { }
                    out.add(r);
                }
                // в списке остаются и удалённые приложения: иначе записи нельзя было бы снять
                for (String p : Prefs.blacklist()) {
                    if (seen.contains(p)) continue;
                    Row r = new Row();
                    r.pkg = p; r.label = p; r.sub = "Не установлено"; r.installed = false;
                    out.add(r);
                }
                Collections.sort(out, new Comparator<Row>() {
                    @Override public int compare(Row a, Row b) { return a.label.compareToIgnoreCase(b.label); }
                });
                App.main.post(new Runnable() {
                    @Override public void run() {
                        if (!alive) return;
                        rows.clear(); rows.addAll(out);
                        loaded = true;
                        render();
                    }
                });
            }
        });
    }

    private void render() {
        if (!loaded || list == null) return;
        final Context c = ctx;
        list.removeAllViews();
        Set<String> black = Prefs.blacklist();
        summary.setText(black.isEmpty() ? "Отметьте приложения, которые не нужно проверять на обновления"
                : "Не проверяется: " + black.size() + ". Эти приложения не попадают в список и уведомления об обновлениях");

        String q = et.getText().toString().trim().toLowerCase(Locale.getDefault());
        LinearLayout on = Cards.card(c), off = Cards.card(c);
        on.setLayoutParams(UI.lp(UI.MATCH, UI.WRAP, 0, 0, 0, 0));
        off.setLayoutParams(UI.lp(UI.MATCH, UI.WRAP, 0, 0, 0, 0));
        for (final Row r : rows) {
            if (!q.isEmpty() && !r.label.toLowerCase(Locale.getDefault()).contains(q) && !r.pkg.toLowerCase(Locale.getDefault()).contains(q)) continue;
            boolean blocked = black.contains(r.pkg);
            ImageView ic = UI.appIcon(c, 40, 10);
            if (r.icon != null) ic.setImageDrawable(r.icon);
            Cards.row(c, blocked ? on : off, ic, r.label, r.sub,
                    Cards.toggle(c, blocked, new CompoundButton.OnCheckedChangeListener() {
                        @Override public void onCheckedChanged(CompoundButton b, boolean checked) {
                            if (checked == Prefs.isBlacklisted(r.pkg)) return;
                            Prefs.setBlacklisted(r.pkg, checked);
                            Updates.removeUpdated(r.pkg);
                            for (int i = Updates.current.size() - 1; i >= 0; i--) if (Updates.current.get(i).info.pkg.equals(r.pkg)) Updates.current.remove(i);
                            for (int i = Updates.skipped.size() - 1; i >= 0; i--) if (Updates.skipped.get(i).info.pkg.equals(r.pkg)) Updates.skipped.remove(i);
                            host.setBadge(Updates.updates.size());
                            Updates.persist();
                            if (!checked) host.toast("Приложение вернётся в проверку после следующего обновления списка");
                            render();
                        }
                    }), null);
        }
        if (on.getChildCount() > 0) {
            list.addView(Cards.group(c, "Не проверяются (" + (on.getChildCount() + 1) / 2 + ")"));
            list.addView(on);
            if (q.isEmpty()) {
                list.addView(UI.button(c, "Очистить чёрный список", false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        new android.app.AlertDialog.Builder(ctx).setTitle("Очистить чёрный список?")
                                .setMessage("Все приложения снова будут проверяться на обновления.")
                                .setPositiveButton("Очистить", new android.content.DialogInterface.OnClickListener() {
                                    @Override public void onClick(android.content.DialogInterface d, int w) {
                                        Prefs.clearBlacklist();
                                        host.toast("Чтобы вернуть приложения в список, нажмите «Обновить» на вкладке «Обновления»");
                                        render();
                                    }
                                }).setNegativeButton("Отмена", null).show();
                    }
                }), UI.lp(UI.MATCH, 44, 0, 10, 0, 0));
            }
        }
        if (off.getChildCount() > 0) {
            list.addView(Cards.group(c, "Проверяются"));
            list.addView(off);
        }
        if (on.getChildCount() == 0 && off.getChildCount() == 0) {
            list.addView(UI.tv(c, "Ничего не найдено", 15, T.text2, 0), UI.lp(UI.WRAP, UI.WRAP, 8, 24, 8, 0));
        }
    }
}
