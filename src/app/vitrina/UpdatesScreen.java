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
    private final Map<String, TextView> verViews = new HashMap<>();
    private final Map<String, TextView> errViews = new HashMap<>();
    private final Map<String, Wn> wnViews = new HashMap<>();

    /** Блок «Что нового» под строкой обновления: рамка, подпись, текст и подсказка «Показать всё». */
    private static class Wn {
        View box;
        TextView body, hint;
        boolean open;
    }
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
        Updates.pruneUninstalled(ctx);                      // удалённые приложения убираем из списков (например, после «Удалить» в разделе переустановки)
        host.setBadge(Updates.updates.size());
        if (Prefs.checkOnStart()) Updates.scanIfStale(ctx);   // выключено: проверяем только по кнопке, результат хранится между запусками
        Installer.recoverStuck(ctx);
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

    private boolean showNotFound;

    private void render() {
        listBox.removeAllViews();
        btns.clear();
        infos.clear();
        verViews.clear();
        errViews.clear();
        wnViews.clear();
        final Context c = ctx;
        final java.util.List<Updates.Item> pending = new java.util.ArrayList<>(), conflicted = new java.util.ArrayList<>();
        for (Updates.Item it : Updates.updates) (Prefs.isConflict(it.info.pkg) ? conflicted : pending).add(it);

        if (Updates.scanning) {
            status.setText("Проверяем установленные приложения: " + Updates.done + " из " + Updates.total
                    + (Updates.found > 0 ? " · найдено обновлений: " + Updates.found : ""));
        } else if (Updates.lastScan == 0) {
            status.setText("Проверка ещё не выполнялась. Нажмите кнопку обновления, чтобы проверить");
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
            status.setText((pending.isEmpty() ? "Все обновляемые приложения актуальны" : "Доступно обновлений: " + pending.size())
                    + " · проверено " + ago(Updates.lastScan));
        }
        if (!Updates.scanning && Updates.lastScan != 0 && Updates.error == null && Updates.total > 0) {
            status.append("\nПроверено приложений: " + Updates.total + " · обновления: " + pending.size()
                    + (conflicted.isEmpty() ? "" : " · требует переустановки: " + conflicted.size())
                    + " · актуальны: " + Updates.current.size()
                    + (Updates.maybe.isEmpty() ? "" : " · возможно: " + Updates.maybe.size())
                    + (Updates.notFound.isEmpty() ? "" : " · нет в RuStore: " + Updates.notFound.size()));
        }
        if (!pending.isEmpty()) {
            final int ready = countReady(pending);
            if (ready > 0) {
                listBox.addView(UI.button(c, "Установить все (" + ready + ")", true, new View.OnClickListener() {
                    @Override public void onClick(View v) { installAll(); }
                }), UI.lp(UI.MATCH, 48, 16, 4, 16, 8));
                listBox.addView(UI.button(c, "Обновить все (" + pending.size() + ")", false, new View.OnClickListener() {
                    @Override public void onClick(View v) { updateAll(); }
                }), UI.lp(UI.MATCH, 48, 16, 0, 16, 8));
            } else {
                listBox.addView(UI.button(c, "Обновить все (" + pending.size() + ")", true, new View.OnClickListener() {
                    @Override public void onClick(View v) { updateAll(); }
                }), UI.lp(UI.MATCH, 48, 16, 4, 16, 8));
            }
            for (Updates.Item it : pending) listBox.addView(updateRow(it));
        }
        if (!conflicted.isEmpty()) {
            listBox.addView(Comp.sectionTitle(c, "Требует переустановки (" + conflicted.size() + ")", null, null));
            listBox.addView(UI.tv(c, "Приложение установлено с другой подписью (другой магазин или ручная установка). Android не ставит обновление "
                    + "поверх такой версии — удалите приложение и установите заново из RuStore.", 12.5f, T.text2, 0), UI.lp(UI.MATCH, UI.WRAP, 20, 0, 20, 8));
            for (Updates.Item it : conflicted) listBox.addView(updateRow(it));
        }
        if (!Updates.updates.isEmpty()) loadDetails();
        if (!Updates.skipped.isEmpty()) {
            LinearLayout sk = Cards.card(c);
            sk.setLayoutParams(UI.lp(UI.MATCH, UI.WRAP, 16, 14, 16, 4));
            Cards.row(c, sk, Icons.CLOSE, "Пропущенные обновления", "Не показываются в списке и уведомлениях",
                    Cards.value(c, String.valueOf(Updates.skipped.size())), new Runnable() {
                        @Override public void run() {
                            new android.app.AlertDialog.Builder(ctx).setTitle("Вернуть пропущенные версии?")
                                    .setMessage("Пропущенные версии снова появятся в списке обновлений. Чёрный список приложений не меняется.")
                                    .setPositiveButton("Вернуть", new android.content.DialogInterface.OnClickListener() {
                                        @Override public void onClick(android.content.DialogInterface d, int w) {
                                            Prefs.clearSkippedVersions();
                                            Updates.lastScan = 0;
                                            Updates.scan(ctx);
                                        }
                                    }).setNegativeButton("Отмена", null).show();
                        }
                    });
            listBox.addView(sk);
        }
        if (!Updates.maybe.isEmpty()) {
            listBox.addView(Comp.sectionTitle(c, "Возможно, есть новая версия (" + Updates.maybe.size() + ")", null, null));
            listBox.addView(UI.tv(c, "Номер версии в RuStore новее, но код сборки не выше вашего, поэтому Android не даст установить поверх.", 12.5f, T.text2, 0),
                    UI.lp(UI.MATCH, UI.WRAP, 20, 0, 20, 8));
            LinearLayout mb = Cards.card(c);
            mb.setLayoutParams(UI.lp(UI.MATCH, UI.WRAP, 16, 0, 16, 4));
            for (final Updates.Item it : Updates.maybe) {
                ImageView ic = UI.appIcon(c, 40, 10);
                Img.icon(ic, it.info.icon);
                Cards.row(c, mb, ic, it.info.name, "В RuStore " + it.storeName + ", у вас " + it.installedName, Cards.chevron(c), new Runnable() {
                    @Override public void run() {
                        final Models.Brief b = Models.Brief.from(it.info);
                        host.openApp(b, b.pkg);
                    }
                });
            }
            listBox.addView(mb);
        }
        if (!Updates.notFound.isEmpty()) {
            LinearLayout nf = Cards.card(c);
            nf.setLayoutParams(UI.lp(UI.MATCH, UI.WRAP, 16, 10, 16, 4));
            Cards.row(c, nf, Icons.SEARCH, "Нет в RuStore (" + Updates.notFound.size() + ")",
                    showNotFound ? "Нажмите, чтобы свернуть" : "Их обновления Витрина проверить не может", Cards.chevron(c), new Runnable() {
                        @Override public void run() { showNotFound = !showNotFound; render(); }
                    });
            if (showNotFound) for (final Updates.Item it : Updates.notFound) {
                ImageView ic = UI.appIcon(c, 40, 10);
                try { ic.setImageDrawable(c.getPackageManager().getApplicationIcon(it.info.pkg)); } catch (Throwable ignored) { }
                Cards.row(c, nf, ic, it.info.name, "У вас " + it.installedName + " · нажмите, чтобы поискать по названию", null, new Runnable() {
                    @Override public void run() { host.openSearch(it.info.name); }
                });
            }
            listBox.addView(nf);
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
        final LinearLayout box = UI.col(ctx);
        LinearLayout r = UI.row(ctx);
        r.setPadding(UI.dp(16), UI.dp(10), UI.dp(12), UI.dp(6));
        UI.press(r, 0x00000000, 0);
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { host.openApp(Models.Brief.from(info), info.pkg); }
        });
        View.OnLongClickListener skip = new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { askSkip(it); return true; }
        };
        r.setOnLongClickListener(skip);
        ImageView ic = UI.appIcon(ctx, 52, 13);
        Img.icon(ic, info.icon);
        r.addView(ic);
        LinearLayout t = UI.col(ctx);
        TextView name = UI.line(ctx, info.name, 16, T.text, 1);
        name.setSingleLine(false);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(name);
        String ver = (it.installedName.isEmpty() ? String.valueOf(it.installed) : it.installedName) + " → "
                + (info.versionName.isEmpty() ? String.valueOf(info.versionCode) : info.versionName);
        TextView verLine = UI.line(ctx, ver + (info.fileSize > 0 ? "  ·  " + Util.size(info.fileSize) : ""), 12.5f, T.text2, 0);
        verLine.setSingleLine(false);
        verLine.setMaxLines(2);
        verLine.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(verLine, UI.lp(UI.MATCH, UI.WRAP, 0, 2, 0, 0));
        verViews.put(info.pkg, verLine);
        r.addView(t, UI.lp(0, UI.WRAP, 14, 0, 8, 0));
        ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        final boolean conflict = Prefs.isConflict(info.pkg);
        final TextView b = UI.button(ctx, conflict ? "Удалить" : "Обновить", false, null);
        b.setMinHeight(UI.dp(38));
        b.setPadding(UI.dp(16), 0, UI.dp(16), 0);
        if (conflict) {
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { uninstall(info.pkg); }
            });
        } else {
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { act(info); }
            });
            btns.put(info.pkg, b);
        }
        r.addView(b);
        box.addView(r);

        // Пояснение под строкой: причина ошибки установки или «конфликт подписи»
        final TextView errLine = UI.tv(ctx, "", 12.5f, T.danger, 0);
        errLine.setLineSpacing(0, 1.12f);
        errLine.setPadding(UI.dp(16), 0, UI.dp(16), UI.dp(8));
        errLine.setVisibility(View.GONE);
        box.addView(errLine);
        errViews.put(info.pkg, errLine);
        if (conflict) {
            String src = "";
            try { src = Updates.sourceName(Updates.source(ctx.getPackageManager(), info.pkg)); } catch (Throwable ignored) { }
            errLine.setTextColor(T.text2);
            errLine.setText("Подпись не совпадает с RuStore" + (src.isEmpty() ? "" : " (установлено: " + src + ")")
                    + " — обновить поверх нельзя. Удалите приложение и установите заново.");
            errLine.setVisibility(View.VISIBLE);
        } else {
            paint(b, Installs.get(info.pkg), info.pkg);
        }

        // «Что нового»: отдельная карточка под строкой. Подпись и «Показать всё» подсказывают, что её можно раскрыть
        final Wn w = new Wn();
        LinearLayout card = UI.col(ctx);
        card.setPadding(UI.dp(12), UI.dp(8), UI.dp(12), UI.dp(10));
        UI.press(card, T.surface, 12);
        LinearLayout head = UI.row(ctx);
        head.addView(UI.tv(ctx, "Что нового", 12, T.accent, 2), UI.weight(UI.WRAP, 1));
        w.hint = UI.tv(ctx, "Показать всё ▾", 12, T.accent, 0);
        w.hint.setVisibility(View.GONE);
        head.addView(w.hint);
        card.addView(head);
        w.body = UI.tv(ctx, "", 13.5f, T.text, 0);
        w.body.setLineSpacing(0, 1.12f);
        w.body.setMaxLines(3);
        w.body.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(w.body, UI.lp(UI.MATCH, UI.WRAP, 0, 3, 0, 0));
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (w.hint.getVisibility() != View.VISIBLE) return;      // текст короткий: раскрывать нечего
                w.open = !w.open;
                w.body.setMaxLines(w.open ? 200 : 3);
                w.hint.setText(w.open ? "Свернуть ▴" : "Показать всё ▾");
            }
        });
        card.setOnLongClickListener(skip);
        w.box = card;
        card.setVisibility(View.GONE);
        box.addView(card, UI.lp(UI.MATCH, UI.WRAP, 16, 0, 16, 8));
        wnViews.put(info.pkg, w);
        applyDetail(it);
        return box;
    }

    private static String detailKey(Updates.Item it) { return it.info.pkg + ":" + it.info.versionCode; }

    /** Подставляет в строку обновления версию, размер и «что нового», если они уже загружены. */
    private void applyDetail(Updates.Item it) {
        Models.Info d = Updates.details.get(detailKey(it));
        TextView ver = verViews.get(it.info.pkg);
        final Wn w = wnViews.get(it.info.pkg);
        if (d == null || ver == null || w == null) return;
        String vn = d.versionName.isEmpty() ? String.valueOf(it.info.versionCode) : d.versionName;
        String old = it.installedName.isEmpty() ? String.valueOf(it.installed) : it.installedName;
        ver.setText(old + " → " + vn + (d.fileSize > 0 ? "  ·  " + Util.size(d.fileSize) : ""));
        String text = d.whatsNew == null ? "" : d.whatsNew.trim();
        if (text.isEmpty()) { w.box.setVisibility(View.GONE); return; }
        w.body.setText(text);
        w.box.setVisibility(View.VISIBLE);
        // подсказку «Показать всё» показываем, только если текст реально обрезан тремя строками
        w.hint.setVisibility(text.length() > 110 || text.split("\\n").length > 3 ? View.VISIBLE : View.GONE);
        w.body.post(new Runnable() {
            @Override public void run() {
                android.text.Layout l = w.body.getLayout();
                if (l != null && !w.open) {
                    int last = l.getLineCount() - 1;
                    w.hint.setVisibility(last >= 0 && l.getEllipsisCount(last) > 0 ? View.VISIBLE : View.GONE);
                }
            }
        });
    }

    /** По одному запросу на приложение с обновлением, по очереди, не больше 40 за раз; результат кешируется до перезапуска. */
    private void loadDetails() {
        if (Updates.detailsLoading) return;
        final java.util.List<Updates.Item> todo = new java.util.ArrayList<>();
        for (Updates.Item it : Updates.updates) {
            if (Updates.details.containsKey(detailKey(it))) applyDetail(it);
            else if (todo.size() < (Prefs.fast() ? 8 : 40)) todo.add(it);      // быстрый режим: меньше запросов за подробностями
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
        Updates.persist();
        host.setBadge(Updates.updates.size());
        render();
    }

    private void askSkipApp(final Updates.Item it) {
        new android.app.AlertDialog.Builder(ctx).setTitle("Больше не проверять?")
                .setMessage(it.info.name + ": приложение попадёт в чёрный список и не будет проверяться. Вернуть его можно в «Настройки → Исключения из проверки».")
                .setPositiveButton("Не проверять", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        Prefs.setBlacklisted(it.info.pkg, true);
                        Updates.removeFromLists(it.info.pkg);
                        host.setBadge(Updates.updates.size());
                        render();
                    }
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
        if (st.kind == Installs.INSTALLING) { Installer.cancelInstall(ctx, info.pkg); return; }
        if (!MainActivity.canInstall(ctx)) { MainActivity.askInstallPermission(host.activity()); return; }
        if (st.kind == Installs.READY) Installer.commitReady(ctx, info.pkg, info.name);
        else DownloadService.start(ctx, info);
    }

    private int countReady(java.util.List<Updates.Item> pending) {
        int n = 0;
        for (Updates.Item it : pending) if (Installs.get(it.info.pkg).kind == Installs.READY) n++;
        return n;
    }

    /** Ставит все уже скачанные обновления; системные окна подтверждения идут одно за другим. */
    private void installAll() {
        if (!MainActivity.canInstall(ctx)) { MainActivity.askInstallPermission(host.activity()); return; }
        int n = 0;
        for (Updates.Item it : Updates.updates) {
            if (Prefs.isConflict(it.info.pkg)) continue;
            if (Installs.get(it.info.pkg).kind == Installs.READY) { Installer.commitReady(ctx, it.info.pkg, it.info.name); n++; }
        }
        host.toast(n > 0 ? "Установка запущена: " + n : "Нет готовых к установке");
    }

    private void updateAll() {
        if (!MainActivity.canInstall(ctx)) { MainActivity.askInstallPermission(host.activity()); return; }
        int n = 0;
        for (Updates.Item it : Updates.updates) {
            if (Prefs.isConflict(it.info.pkg)) continue;
            Installs.St st = Installs.get(it.info.pkg);
            if (st.kind == Installs.IDLE || st.kind == Installs.FAILED || st.kind == Installs.SUCCESS) {
                DownloadService.start(ctx, it.info);
                n++;
            }
        }
        host.toast(n > 0 ? "Загрузка запущена: " + n : "Обновления уже загружаются");
    }

    private void uninstall(String pkg) {
        try { ctx.startActivity(new android.content.Intent(android.content.Intent.ACTION_DELETE, android.net.Uri.parse("package:" + pkg))); }
        catch (Throwable t) { host.toast("Не удалось открыть удаление"); }
    }

    private void paint(TextView b, Installs.St st, String pkg) {
        switch (st.kind) {
            case Installs.PREPARING: b.setText("Ожидание…"); break;
            case Installs.DOWNLOADING: b.setText(st.percent() >= 0 ? st.percent() + "%" : "…"); break;
            case Installs.INSTALLING: b.setText("Отмена"); break;
            case Installs.READY: b.setText("Установить"); break;
            case Installs.FAILED: b.setText("Повторить"); break;
            case Installs.SUCCESS: b.setText("Готово"); break;
            default: b.setText("Обновить");
        }
        TextView err = errViews.get(pkg);
        if (err != null) {
            boolean show = st.kind == Installs.FAILED && st.msg != null && !st.msg.isEmpty();
            err.setText(show ? st.msg : "");
            err.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }

    @Override public void onChange(String pkg, Installs.St st) {
        if (!alive) return;
        TextView b = btns.get(pkg);
        if (b != null) paint(b, st, pkg);
        if (st.kind == Installs.FAILED && Prefs.isConflict(pkg)) { render(); return; }   // переводим строку в «Требует переустановки»
        if (st.kind == Installs.READY) { render(); return; }                            // появилась кнопка «Установить все»
        if (st.kind == Installs.SUCCESS) {
            Updates.removeUpdated(pkg);
            host.setBadge(Updates.updates.size());
            render();
        }
    }
}
