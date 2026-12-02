package app.vitrina;

import android.content.Context;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.HashMap;
import java.util.Map;

public class UpdatesScreen extends Screen implements Installs.Listener {
    private LinearLayout listBox;
    private TextView status;
    private final Map<String, TextView> btns = new HashMap<>();
    private final Map<String, Models.Info> infos = new HashMap<>();
    private final Map<String, TextView> verViews = new HashMap<>(), wnViews = new HashMap<>();
    private boolean alive = true;

    @Override View build(final Context c) {
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = UI.col(c);
        col.setPadding(0, UI.dp(8), 0, UI.dp(24));
        sv.addView(col);

        LinearLayout head = UI.row(c);
        head.setPadding(UI.dp(20), UI.dp(12), UI.dp(8), 0);
        head.addView(UI.tv(c, "Обновления", 30, T.text, 2), UI.weight(UI.WRAP, 1));
        head.addView(UI.iconBtn(c, Icons.REFRESH, T.text, new View.OnClickListener() {
            @Override public void onClick(View v) { Updates.lastScan = 0; Updates.scan(ctx); render(); }
        }));
        col.addView(head);
        status = UI.tv(c, "", 13.5f, T.text2, 0);
        col.addView(status, UI.lp(UI.MATCH, UI.WRAP, 20, 2, 20, 8));
        listBox = UI.col(c);
        col.addView(listBox);
        return sv;
    }

    @Override void onShow() {
        Installs.add(this);
        Updates.scanIfStale(ctx);
        render();
    }

    @Override void onHide() { Installs.remove(this); }
    @Override void onDestroy() { alive = false; Installs.remove(this); }
    @Override void onUpdatesChanged() { if (alive && view != null) render(); }

    private static String ago(long t) {
        long m = (System.currentTimeMillis() - t) / 60000;
        if (m < 1) return "только что";
        if (m < 60) return m + " мин назад";
        long h = m / 60;
        return h < 24 ? h + " ч назад" : (h / 24) + " дн. назад";
    }

    private void render() {
        listBox.removeAllViews();
        btns.clear();
        infos.clear();
        verViews.clear();
        wnViews.clear();
        final Context c = ctx;

        if (Updates.scanning) {
            status.setText("Проверяем установленные приложения: " + Updates.done + " из " + Updates.total
                    + (Updates.found > 0 ? " · найдено обновлений: " + Updates.found : ""));
        } else if (Updates.lastScan == 0) {
            status.setText("Проверка ещё не выполнялась");
        } else if (Updates.error != null) {
            status.setText("Не удалось проверить: " + Updates.error);
        } else if (Updates.total == 0) {
            status.setText("Нечего проверять: по умолчанию сверяются только приложения, установленные из RuStore или Витрины. "
                    + "Чтобы проверять все, включите это в настройках.");
        } else if (Updates.updates.isEmpty() && Updates.current.isEmpty()) {
            status.setText("Ни одно из " + Updates.total + " приложений не найдено в каталоге RuStore.");
        } else if (Updates.updates.isEmpty()) {
            status.setText("Все приложения из каталога RuStore актуальны · проверено " + ago(Updates.lastScan));
        } else {
            status.setText("Доступно обновлений: " + Updates.updates.size() + " · проверено " + ago(Updates.lastScan));
        }

        if (!Updates.updates.isEmpty()) {
            listBox.addView(UI.button(c, "Обновить все (" + Updates.updates.size() + ")", true, new View.OnClickListener() {
                @Override public void onClick(View v) { updateAll(); }
            }), UI.lp(UI.MATCH, 48, 16, 4, 16, 8));
            for (Updates.Item it : Updates.updates) listBox.addView(updateRow(it));
            loadDetails();
        }
        if (!Updates.skipped.isEmpty()) {
            LinearLayout sk = Cards.card(c);
            sk.setLayoutParams(UI.lp(UI.MATCH, UI.WRAP, 16, 14, 16, 4));
            Cards.row(c, sk, Icons.CLOSE, "Пропущенные обновления", "Не показываются в списке и уведомлениях",
                    Cards.value(c, String.valueOf(Updates.skipped.size())), new Runnable() {
                        @Override public void run() {
                            new android.app.AlertDialog.Builder(ctx).setTitle("Вернуть пропущенные и скрытые?")
                                    .setMessage("Пропущенные версии и скрытые приложения снова появятся в списке обновлений.")
                                    .setPositiveButton("Вернуть", new android.content.DialogInterface.OnClickListener() {
                                        @Override public void onClick(android.content.DialogInterface d, int w) {
                                            Prefs.clearIgnored();
                                            Updates.lastScan = 0;
                                            Updates.scan(ctx);
                                        }
                                    }).setNegativeButton("Отмена", null).show();
                        }
                    });
            listBox.addView(sk);
        }
        if (!Updates.current.isEmpty()) {
            listBox.addView(Comp.sectionTitle(c, "Актуальные версии (" + Updates.current.size() + ")", null, null));
            for (final Updates.Item it : Updates.current) {
                final Models.Brief b = Models.Brief.from(it.info);
                listBox.addView(Comp.appRow(c, b, new Runnable() {
                    @Override public void run() { host.openApp(b, b.pkg); }
                }));
            }
        }
        if (!Updates.scanning && Updates.lastScan != 0) {
            TextView note = UI.tv(c, "Сверяются только приложения, найденные в RuStore. Чтобы пропустить версию или скрыть приложение, удерживайте строку обновления. Если приложение установлено с иной подписью, "
                    + "система не даст обновить его поверх — потребуется удалить и поставить заново.",
                    12.5f, T.text2, 0);
            note.setLineSpacing(0, 1.15f);
            listBox.addView(note, UI.lp(UI.MATCH, UI.WRAP, 20, 20, 20, 0));
        }
    }

    private View updateRow(final Updates.Item it) {
        final Models.Info info = it.info;
        infos.put(info.pkg, info);
        LinearLayout r = UI.row(ctx);
        r.setPadding(UI.dp(16), UI.dp(10), UI.dp(12), UI.dp(10));
        UI.press(r, 0x00000000, 0);
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { host.openApp(Models.Brief.from(info), info.pkg); }
        });
        r.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { askSkip(it); return true; }
        });
        ImageView ic = UI.appIcon(ctx, 52, 13);
        Img.icon(ic, info.icon);
        r.addView(ic);
        LinearLayout t = UI.col(ctx);
        t.addView(UI.line(ctx, info.name, 16, T.text, 1));
        String ver = (it.installedName.isEmpty() ? String.valueOf(it.installed) : it.installedName) + " → "
                + (info.versionName.isEmpty() ? String.valueOf(info.versionCode) : info.versionName);
        TextView verLine = UI.line(ctx, ver + (info.fileSize > 0 ? "  ·  " + Util.size(info.fileSize) : ""), 12.5f, T.text2, 0);
        t.addView(verLine, UI.lp(UI.MATCH, UI.WRAP, 0, 2, 0, 0));
        // «Что нового» под строкой версии: подгружается отдельно, тап по тексту раскрывает его целиком
        final TextView wn = UI.tv(ctx, "", 13, T.text2, 0);
        wn.setLineSpacing(0, 1.1f);
        wn.setMaxLines(3);
        wn.setEllipsize(android.text.TextUtils.TruncateAt.END);
        wn.setVisibility(View.GONE);
        wn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean open = wn.getMaxLines() > 3;
                wn.setMaxLines(open ? 3 : 100);
            }
        });
        t.addView(wn, UI.lp(UI.MATCH, UI.WRAP, 0, 4, 0, 0));
        verViews.put(info.pkg, verLine);
        wnViews.put(info.pkg, wn);
        applyDetail(it);
        r.addView(t, UI.lp(0, UI.WRAP, 14, 0, 8, 0));
        ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        final TextView b = UI.button(ctx, "Обновить", false, null);
        b.setMinHeight(UI.dp(38));
        b.setPadding(UI.dp(16), 0, UI.dp(16), 0);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { act(info); }
        });
        btns.put(info.pkg, b);
        paint(b, Installs.get(info.pkg));
        r.addView(b);
        return r;
    }

    private static String detailKey(Updates.Item it) { return it.info.pkg + ":" + it.info.versionCode; }

    /** Подставляет в строку обновления версию, размер и «что нового», если они уже загружены. */
    private void applyDetail(Updates.Item it) {
        Models.Info d = Updates.details.get(detailKey(it));
        TextView ver = verViews.get(it.info.pkg), wn = wnViews.get(it.info.pkg);
        if (d == null || ver == null || wn == null) return;
        String vn = d.versionName.isEmpty() ? String.valueOf(it.info.versionCode) : d.versionName;
        String old = it.installedName.isEmpty() ? String.valueOf(it.installed) : it.installedName;
        ver.setText(old + " → " + vn + (d.fileSize > 0 ? "  ·  " + Util.size(d.fileSize) : ""));
        String text = d.whatsNew == null ? "" : d.whatsNew.trim();
        if (text.isEmpty()) { wn.setVisibility(View.GONE); return; }
        wn.setText(text);
        wn.setVisibility(View.VISIBLE);
    }

    /** По одному запросу на приложение с обновлением, по очереди, не больше 40 за раз; результат кэшируется до перезапуска. */
    private void loadDetails() {
        if (Updates.detailsLoading) return;
        final java.util.List<Updates.Item> todo = new java.util.ArrayList<>();
        for (Updates.Item it : Updates.updates) {
            if (Updates.details.containsKey(detailKey(it))) applyDetail(it);
            else if (todo.size() < 40) todo.add(it);
        }
        if (todo.isEmpty()) return;
        Updates.detailsLoading = true;
        App.io.execute(new Runnable() {
            @Override public void run() {
                try {
                    for (final Updates.Item it : todo) {
                        if (!alive) break;
                        try {
                            final Models.Info d = Api.info(it.info.pkg);
                            App.main.post(new Runnable() {
                                @Override public void run() {
                                    Updates.details.put(detailKey(it), d);
                                    if (alive) applyDetail(it);
                                }
                            });
                        } catch (Throwable ignored) { }   // нет подробностей — строка остаётся как была
                    }
                } finally {
                    Updates.detailsLoading = false;
                }
            }
        });
    }

    private void askSkip(final Updates.Item it) {
        new android.app.AlertDialog.Builder(ctx).setTitle(it.info.name)
                .setItems(new String[]{"Пропустить эту версию", "Больше не проверять это приложение"},
                        new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int which) {
                                if (which == 0) askSkipVersion(it); else askSkipApp(it);
                            }
                        }).setNegativeButton("Отмена", null).show();
    }

    private void doSkip(Updates.Item it) {
        Updates.removeUpdated(it.info.pkg);
        Updates.skipped.add(it);
        host.setBadge(Updates.updates.size());
        render();
    }

    private void askSkipApp(final Updates.Item it) {
        new android.app.AlertDialog.Builder(ctx).setTitle("Больше не проверять?")
                .setMessage(it.info.name + ": обновления этого приложения не будут показываться в списке и уведомлениях, пока вы не нажмёте «Вернуть» в блоке «Пропущенные обновления».")
                .setPositiveButton("Не проверять", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) { Prefs.ignoreApp(it.info.pkg); doSkip(it); }
                }).setNegativeButton("Отмена", null).show();
    }

    private void askSkipVersion(final Updates.Item it) {
        new android.app.AlertDialog.Builder(ctx).setTitle("Пропустить эту версию?")
                .setMessage(it.info.name + ": новая версия не будет показываться в списке и уведомлениях. Следующую версию вы увидите.")
                .setPositiveButton("Пропустить", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        Prefs.ignore(it.info.pkg, it.info.versionCode);
                        doSkip(it);
                    }
                }).setNegativeButton("Отмена", null).show();
    }

    private void act(Models.Info info) {
        Installs.St st = Installs.get(info.pkg);
        if (st.kind == Installs.PREPARING || st.kind == Installs.DOWNLOADING) { Installs.cancel(info.pkg); return; }
        if (st.kind == Installs.INSTALLING) return;
        if (!MainActivity.canInstall(ctx)) { MainActivity.askInstallPermission(host.activity()); return; }
        if (st.kind == Installs.READY) Installer.commitReady(ctx, info.pkg, info.name);
        else DownloadService.start(ctx, info);
    }

    private void updateAll() {
        if (!MainActivity.canInstall(ctx)) { MainActivity.askInstallPermission(host.activity()); return; }
        int n = 0;
        for (Updates.Item it : Updates.updates) {
            Installs.St st = Installs.get(it.info.pkg);
            if (st.kind == Installs.IDLE || st.kind == Installs.FAILED || st.kind == Installs.SUCCESS) {
                DownloadService.start(ctx, it.info);
                n++;
            }
        }
        host.toast(n > 0 ? "Загрузка запущена: " + n : "Обновления уже загружаются");
    }

    private void paint(TextView b, Installs.St st) {
        switch (st.kind) {
            case Installs.PREPARING: b.setText("Ожидание…"); break;
            case Installs.DOWNLOADING: b.setText(st.percent() >= 0 ? st.percent() + "%" : "…"); break;
            case Installs.INSTALLING: b.setText("Установка"); break;
            case Installs.READY: b.setText("Установить"); break;
            case Installs.FAILED: b.setText("Повторить"); break;
            case Installs.SUCCESS: b.setText("Готово"); break;
            default: b.setText("Обновить");
        }
    }

    @Override public void onChange(String pkg, Installs.St st) {
        if (!alive) return;
        TextView b = btns.get(pkg);
        if (b != null) paint(b, st);
        if (st.kind == Installs.SUCCESS) {
            Updates.removeUpdated(pkg);
            host.setBadge(Updates.updates.size());
            render();
        }
    }
}
