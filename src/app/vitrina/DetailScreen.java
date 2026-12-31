package app.vitrina;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

public class DetailScreen extends Screen implements Installs.Listener {
    final String pkg;
    private final Models.Brief preview;
    private Models.Info info;
    private LinearLayout content, actionBox;
    private StateView state;
    private FrameLayout favBtn, body;
    private LinearLayout leftCol, rightCol;
    private boolean twoPane;
    private TextView dlLabel;
    private View dlBar, dlBarFill;
    private ProgressBar dlProgress;

    @Override int maxWidthDp() { return 1180; }
    private boolean alive = true;

    DetailScreen(String pkg, Models.Brief preview) { this.pkg = pkg; this.preview = preview; }

    @Override View build(final Context c) {
        LinearLayout root = UI.col(c);
        View share = UI.iconBtn(c, Icons.SHARE, T.text, new View.OnClickListener() {
            @Override public void onClick(View v) {
                String name = info != null ? info.name : (preview != null ? preview.name : pkg);
                Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, name + "\nhttps://www.rustore.ru/catalog/app/" + pkg);
                c.startActivity(Intent.createChooser(i, "Поделиться"));
            }
        });
        favBtn = UI.iconBtn(c, Favs.has(pkg) ? Icons.BOOKMARK_FILLED : Icons.BOOKMARK, Favs.has(pkg) ? T.accent : T.text, new View.OnClickListener() {
            @Override public void onClick(View v) {
                Models.Brief b = info != null ? Models.Brief.from(info) : preview;
                if (b == null) { host.toast("Подождите, приложение ещё загружается"); return; }
                boolean now = Favs.toggle(b);
                paintFav();
                host.toast(now ? "Добавлено в избранное" : "Убрано из избранного");
            }
        });
        root.addView(Comp.topBar(c, "", new Runnable() { @Override public void run() { host.pop(); } }, favBtn, share));
        body = new FrameLayout(c);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        buildPanes();
        showPreview();
        load();
        return root;
    }

    private boolean wantTwoPane() { return ctx.getResources().getConfiguration().screenWidthDp >= 840; }

    /** Широкий экран: слева шапка, установка и скриншоты, справа описание, отзывы и сведения (каждая панель прокручивается отдельно). */
    private void buildPanes() {
        Context c = ctx;
        twoPane = wantTwoPane();
        body.removeAllViews();
        leftCol = UI.col(c);
        rightCol = twoPane ? UI.col(c) : null;
        content = leftCol;
        ScrollView l = new ScrollView(c);
        l.setVerticalScrollBarEnabled(false);
        l.addView(leftCol);
        if (!twoPane) { body.addView(l, new FrameLayout.LayoutParams(-1, -1)); return; }
        LinearLayout row = UI.row(c);
        row.setGravity(Gravity.TOP);
        row.addView(l, new LinearLayout.LayoutParams(UI.dp(400), -1));
        ScrollView r = new ScrollView(c);
        r.setVerticalScrollBarEnabled(false);
        r.addView(rightCol);
        row.addView(r, new LinearLayout.LayoutParams(0, -1, 1f));
        body.addView(row, new FrameLayout.LayoutParams(-1, -1));
    }

    @Override void onResize() {
        if (info != null && wantTwoPane() != twoPane) render();
    }

    private void paintFav() {
        boolean on = Favs.has(pkg);
        favBtn.setContentDescription(on ? "Убрать из избранного" : "Добавить в избранное");
        ((ImageView) favBtn.getChildAt(0)).setImageDrawable(Icons.get(on ? Icons.BOOKMARK_FILLED : Icons.BOOKMARK, on ? T.accent : T.text));
    }

    private void showPreview() {
        content.removeAllViews();
        if (preview != null) content.addView(header(preview.icon, preview.name, "", preview.desc));
        state = new StateView(ctx);
        content.addView(state, new LinearLayout.LayoutParams(-1, UI.dp(220)));
    }

    private void load() {
        state.loading();
        App.io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final Models.Info i = Api.info(pkg);
                    App.main.post(new Runnable() { @Override public void run() { if (alive) { info = i; if (Prefs.showRecent()) Recent.push(Models.Brief.from(i)); render(); } } });
                } catch (final Throwable t) {
                    App.main.post(new Runnable() {
                        @Override public void run() {
                            if (alive) state.error(Http.friendly(t), new Runnable() { @Override public void run() { load(); } });
                        }
                    });
                }
            }
        });
    }

    private View header(String icon, String name, String company, String sub) {
        LinearLayout r = UI.row(ctx);
        r.setPadding(UI.dp(16), UI.dp(4), UI.dp(16), UI.dp(8));
        ImageView ic = UI.appIcon(ctx, 88, 22);
        Img.icon(ic, icon);
        r.addView(ic);
        LinearLayout t = UI.col(ctx);
        TextView n = UI.tv(ctx, name, 22, T.text, 2);
        n.setMaxLines(2);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(n);
        if (!company.isEmpty()) t.addView(UI.line(ctx, company, 15, T.accent, 1), UI.lp(UI.MATCH, UI.WRAP, 0, 3, 0, 0));
        if (!sub.isEmpty()) {
            TextView s = UI.tv(ctx, sub, 13.5f, T.text2, 0);
            s.setMaxLines(2);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.addView(s, UI.lp(UI.MATCH, UI.WRAP, 0, 3, 0, 0));
        }
        r.addView(t, UI.lp(0, UI.WRAP, 16, 0, 0, 0));
        ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        return r;
    }

    private void render() {
        final Context c = ctx;
        if (twoPane != wantTwoPane()) buildPanes();
        leftCol.removeAllViews();
        if (rightCol != null) rightCol.removeAllViews();
        content = leftCol;
        String cat = info.cats.isEmpty() ? "" : info.cats.get(0);
        content.addView(header(info.iconFor(), info.name, info.company, cat));

        // --- сводка ---
        List<String[]> cells = new ArrayList<>();
        if (info.rating > 0) cells.add(new String[]{Util.rating(info.rating) + " ★", info.votes > 0 ? Util.count(info.votes) + " оценок" : "Рейтинг"});
        if (info.fileSize > 0) cells.add(new String[]{Util.size(info.fileSize), "Размер"});
        String dl = !info.downloadsText.isEmpty() ? info.downloadsText : (info.downloadsNum > 0 ? Util.count(info.downloadsNum) : "");
        if (!dl.isEmpty()) cells.add(new String[]{dl, "Загрузки"});
        if (!info.age.isEmpty()) cells.add(new String[]{info.age, "Возраст"});
        if (!cells.isEmpty()) {
            LinearLayout stats = UI.row(c);
            stats.setPadding(UI.dp(8), UI.dp(14), UI.dp(8), UI.dp(14));
            for (int i = 0; i < cells.size(); i++) {
                if (i > 0) { View d = new View(c); d.setBackgroundColor(T.outline); stats.addView(d, UI.lp(1, 32)); }
                LinearLayout cell = UI.col(c);
                cell.setPadding(UI.dp(4), 0, UI.dp(4), 0);
                TextView v = UI.line(c, cells.get(i)[0], 15.5f, T.text, 2);
                v.setGravity(Gravity.CENTER);
                cell.addView(v, new LinearLayout.LayoutParams(-1, -2));
                TextView l = UI.tv(c, cells.get(i)[1], 12, T.text2, 0);
                l.setGravity(Gravity.CENTER);
                l.setMaxLines(2);
                cell.addView(l, UI.lp(UI.MATCH, UI.WRAP, 0, 2, 0, 0));
                stats.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
            }
            content.addView(stats);
        }

        // --- установка ---
        actionBox = UI.col(c);
        actionBox.setPadding(UI.dp(16), UI.dp(4), UI.dp(16), UI.dp(4));
        content.addView(actionBox);
        Tv.prefer(actionBox);                 // пульт: при открытии страницы фокус на главной кнопке
        renderActions();

        // --- скриншоты ---
        final java.util.List<String> shownShots = info.shotsFor();         // в каталоге ТВ — скриншоты для ТВ, если они есть
        if (!shownShots.isEmpty()) {
            content.addView(Comp.sectionTitle(c, "Скриншоты", null, null));
            HorizontalScrollView hs = new HorizontalScrollView(c);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout row = UI.row(c);
            row.setPadding(UI.dp(16), 0, UI.dp(8), 0);
            for (int i = 0; i < shownShots.size(); i++) {
                final int idx = i;
                ImageView iv = new ShotImage(c);          // ширина по пропорциям картинки: горизонтальные скриншоты не обрезаются
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setBackground(UI.shape(T.surface2, 14));
                UI.roundClip(iv, 14);
                ((ShotImage) iv).setLandscapeHint(info.landscape.contains(shownShots.get(i)));
                Img.shot(iv, shownShots.get(i));
                iv.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { host.push(new ShotScreen(shownShots, idx)); }
                });
                boolean big = c.getResources().getConfiguration().smallestScreenWidthDp >= 600;   // на планшете скриншоты крупнее
                row.addView(iv, UI.lp(big ? 190 : 140, Prefs.isTv() ? 230 : big ? 338 : 250, 0, 0, 8, 0));
            }
            hs.addView(row);
            content.addView(hs);
        }

        if (twoPane) content = rightCol;

        // --- описание ---
        content.addView(Comp.sectionTitle(c, "Об приложении", null, null));
        LinearLayout aboutCard = Cards.card(c);
        aboutCard.setPadding(UI.dp(16), UI.dp(16), UI.dp(16), UI.dp(14));
        if (!info.shortFor().isEmpty()) {
            TextView lead = UI.tv(c, info.shortFor(), 16.5f, T.text, 1);
            lead.setLineSpacing(0, 1.15f);
            aboutCard.addView(lead, UI.lp(UI.MATCH, UI.WRAP, 0, 0, 0, info.fullFor().isEmpty() ? 0 : 10));
        }
        if (!info.fullFor().isEmpty()) aboutCard.addView(Comp.expandable(c, info.fullFor().trim(), 6, 14.5f, T.text2));
        if (!info.cats.isEmpty()) {
            HorizontalScrollView chipsScroll = new HorizontalScrollView(c);
            chipsScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = UI.row(c);
            for (final String cat0 : info.cats) {
                chips.addView(UI.chip(c, cat0, false, new View.OnClickListener() {
                    @Override public void onClick(View v) { host.openSearch(cat0); }
                }), UI.lp(UI.WRAP, 34, 0, 0, 8, 0));
            }
            chipsScroll.addView(chips);
            aboutCard.addView(chipsScroll, UI.lp(UI.MATCH, UI.WRAP, 0, 12, 0, 0));
        }
        content.addView(aboutCard);

        // --- что нового ---
        if (!info.whatsNewFor().trim().isEmpty()) {
            content.addView(Comp.sectionTitle(c, "Что нового", null, null));
            LinearLayout wn = Cards.card(c);
            wn.setPadding(UI.dp(16), UI.dp(14), UI.dp(16), UI.dp(14));
            LinearLayout hd = UI.row(c);
            TextView ver = UI.tv(c, info.versionName.isEmpty() ? String.valueOf(info.versionCode) : info.versionName, 13.5f, T.accent, 2);
            ver.setPadding(UI.dp(10), UI.dp(3), UI.dp(10), UI.dp(3));
            ver.setBackground(UI.shape(T.accentSoft, 9));
            hd.addView(ver);
            if (!info.updated.isEmpty()) hd.addView(UI.tv(c, Util.date(info.updated), 13, T.text2, 0), UI.lp(UI.WRAP, UI.WRAP, 10, 0, 0, 0));
            wn.addView(hd, UI.lp(UI.MATCH, UI.WRAP, 0, 0, 0, 10));
            wn.addView(Comp.expandable(c, info.whatsNewFor().trim(), 5, 14.5f, T.text));
            content.addView(wn);
        }

        // --- разрешения ---
        addPermissions(c);

        // --- отзывы ---
        content.addView(Comp.sectionTitle(c, "Оценки и отзывы", "Все", new Runnable() {
            @Override public void run() { host.push(new ReviewsScreen(pkg, info.name, info.rating, info.votes)); }
        }));
        if (info.rating > 0) {
            LinearLayout sum = Cards.card(c);
            sum.setOrientation(LinearLayout.HORIZONTAL);
            sum.setGravity(Gravity.CENTER_VERTICAL);
            sum.setPadding(UI.dp(18), UI.dp(16), UI.dp(18), UI.dp(16));
            LinearLayout lc = UI.col(c);
            lc.setGravity(Gravity.CENTER_HORIZONTAL);
            lc.setMinimumWidth(UI.dp(96));
            // явная WRAP-ширина: без неё MATCH-дети в WRAP-колонке сжимаются до ширины самой узкой подписи
            lc.addView(UI.tv(c, Util.rating(info.rating), 46, T.text, 2), UI.lp(UI.WRAP, UI.WRAP));
            lc.addView(Comp.stars(c, (int) Math.round(info.rating), 16), UI.lp(UI.WRAP, UI.WRAP, 0, 2, 0, 0));
            lc.addView(UI.tv(c, info.votes > 0 ? Util.count(info.votes) + " оценок" : "", 12.5f, T.text2, 0), UI.lp(UI.WRAP, UI.WRAP, 0, 5, 0, 0));
            sum.addView(lc, UI.lp(UI.WRAP, UI.WRAP));
            final LinearLayout bars = UI.col(c);
            sum.addView(bars, UI.lp(0, UI.WRAP, 20, 0, 0, 0));
            ((LinearLayout.LayoutParams) bars.getLayoutParams()).weight = 1;
            content.addView(sum);
            if (!Prefs.fast()) loadStats(bars);      // быстрый режим: без разбивки оценок
        }
        final LinearLayout reviews = UI.col(c);
        reviews.setPadding(UI.dp(16), UI.dp(12), UI.dp(16), 0);
        final StateView rst = new StateView(c);
        content.addView(reviews);
        reviews.addView(rst, new LinearLayout.LayoutParams(-1, UI.dp(90)));
        loadReviews(reviews, rst);

        // --- информация ---
        content.addView(Comp.sectionTitle(c, "Информация", null, null));
        LinearLayout kv = Cards.card(c);
        kv.setPadding(0, UI.dp(4), 0, UI.dp(4));
        addKv(kv, "Версия", info.versionName + (info.versionCode > 0 ? " (" + info.versionCode + ")" : ""));
        if (!info.updated.isEmpty()) addKv(kv, "Обновлено", Util.date(info.updated));
        if (!info.published.isEmpty()) addKv(kv, "Опубликовано", Util.date(info.published));
        String req = !info.minAndroid.isEmpty() ? info.minAndroid : Util.androidName(info.minSdk);
        if (!req.isEmpty()) addKv(kv, "Требуется", req + (req.startsWith("Android") ? " и новее" : ""));
        if (info.fileSize > 0) addKv(kv, "Размер", Util.size(info.fileSize));
        if (!info.company.isEmpty()) addKv(kv, "Разработчик", info.company);
        if (!info.cats.isEmpty()) addKv(kv, "Категории", android.text.TextUtils.join(", ", info.cats));
        addKv(kv, "Пакет", info.pkg);
        addKv(kv, "Скачивается из", info.company.isEmpty() ? "Каталог RuStore" : "Каталог RuStore, файл загрузил «" + info.company + "»");
        if (Util.installedVersion(c, pkg) > 0) {
            try { addKv(kv, "Установлено из", Updates.sourceName(Updates.source(c.getPackageManager(), pkg))); }
            catch (Throwable ignored) { }
        }
        content.addView(kv);

        LinearLayout links = Cards.card(c);
        links.setLayoutParams(UI.lp(UI.MATCH, UI.WRAP, 16, 12, 16, 0));
        Cards.row(c, links, Icons.LIST, "История версий", null, Cards.chevron(c), new Runnable() {
            @Override public void run() { host.push(new VersionsScreen(info.appId, info.name)); }
        });
        Cards.row(c, links, Icons.SHARE, "Страница в RuStore", null, Cards.chevron(c), new Runnable() {
            @Override public void run() {
                try { ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.rustore.ru/catalog/app/" + pkg))); }
                catch (Throwable t) { host.toast("Нет приложения для открытия ссылки"); }
            }
        });
        Cards.row(c, links, Icons.INFO, "Совместимость с ТВ",
                info.tvs.isTv() ? "Подходит для ТВ" : info.tvs.phoneOnly() ? "Только смартфон" : "RuStore не указывает",
                Cards.chevron(c), new Runnable() {
                    @Override public void run() {
                        new android.app.AlertDialog.Builder(ctx).setTitle("Совместимость с ТВ")
                                .setMessage(info.tvs.describe() + "\n\nЭти сведения приходят от RuStore. Если приложение для ТВ не отмечено, "
                                        + "а должно быть, скопируйте данные и отправьте их разработчику Витрины.")
                                .setPositiveButton("Закрыть", null)
                                .setNeutralButton("Копировать данные", new android.content.DialogInterface.OnClickListener() {
                                    @Override public void onClick(android.content.DialogInterface d, int w) {
                                        Util.copy(ctx, "Данные RuStore", info.raw);
                                        host.toast("Скопировано");
                                    }
                                }).show();
                    }
                });
        content.addView(links);

        // --- ещё в категории ---
        if (!cat.isEmpty() && !Prefs.fast()) loadSimilar(cat);   // быстрый режим: без лишнего запроса «ещё в категории»
        content.addView(UI.space(c, 32));
    }

    /** Опасные разрешения установленного приложения (или скачанного APK): видны до установки/обновления. */
    private void addPermissions(final Context c) {
        try {
            android.content.pm.PackageManager pm = c.getPackageManager();
            int flags = android.content.pm.PackageManager.GET_PERMISSIONS;
            String[] perms = null;
            if (Util.installedVersion(c, pkg) >= 0) {
                perms = pm.getPackageInfo(pkg, flags).requestedPermissions;
            } else {
                for (java.io.File f : Installer.listFiles(c, pkg)) {
                    if (!f.getName().endsWith(".apk")) continue;
                    android.content.pm.PackageInfo ai = pm.getPackageArchiveInfo(f.getAbsolutePath(), flags);
                    if (ai != null && ai.requestedPermissions != null) { perms = ai.requestedPermissions; break; }
                }
            }
            if (perms == null) return;
            final java.util.LinkedHashSet<String> risky = new java.util.LinkedHashSet<>();
            for (String p : perms) { String n = permName(p); if (n != null) risky.add(n); }
            if (risky.isEmpty()) return;
            StringBuilder sb = new StringBuilder();
            int shown = 0;
            for (String n : risky) { if (shown == 4) { sb.append(" и ещё ").append(risky.size() - 4); break; } if (shown++ > 0) sb.append(" · "); sb.append(n); }
            content.addView(Comp.sectionTitle(c, "Разрешения", null, null));
            LinearLayout pc = Cards.card(c);
            Cards.row(c, pc, Icons.SHIELD, risky.size() + " " + plural(risky.size(), "разрешение", "разрешения", "разрешений"),
                    sb.toString(), Cards.chevron(c), new Runnable() {
                        @Override public void run() {
                            StringBuilder all = new StringBuilder();
                            for (String n : risky) { if (all.length() > 0) all.append("\n• "); else all.append("• "); all.append(n); }
                            new android.app.AlertDialog.Builder(ctx).setTitle("Опасные разрешения")
                                    .setMessage("Приложение запрашивает доступ:\n\n" + all)
                                    .setPositiveButton("Понятно", null).show();
                        }
                    });
            content.addView(pc);
        } catch (Throwable ignored) { }
    }

    private static String plural(int n, String one, String few, String many) {
        int m10 = n % 10, m100 = n % 100;
        if (m10 == 1 && m100 != 11) return one;
        if (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) return few;
        return many;
    }

    /** Названия «опасных» разрешений Android; обычные (интернет, сеть, вибрация) не показываем. */
    private static String permName(String p) {
        if (p == null || !p.startsWith("android.permission.")) return null;
        switch (p.substring("android.permission.".length())) {
            case "CAMERA": return "Камера";
            case "RECORD_AUDIO": return "Микрофон";
            case "ACCESS_FINE_LOCATION": case "ACCESS_COARSE_LOCATION": return "Геолокация";
            case "ACCESS_BACKGROUND_LOCATION": return "Геолокация (фон)";
            case "READ_CONTACTS": case "WRITE_CONTACTS": return "Контакты";
            case "READ_SMS": case "RECEIVE_SMS": case "SEND_SMS": return "СМС";
            case "CALL_PHONE": case "READ_PHONE_STATE": case "READ_CALL_LOG": return "Телефон";
            case "READ_EXTERNAL_STORAGE": case "WRITE_EXTERNAL_STORAGE": return "Файлы";
            case "READ_MEDIA_IMAGES": case "READ_MEDIA_VIDEO": case "READ_MEDIA_AUDIO": return "Медиафайлы";
            case "READ_CALENDAR": case "WRITE_CALENDAR": return "Календарь";
            case "BODY_SENSORS": return "Датчики тела";
            case "REQUEST_INSTALL_PACKAGES": return "Установка APK";
            case "SYSTEM_ALERT_WINDOW": return "Поверх окон";
            case "READ_PHONE_NUMBERS": return "Номер телефона";
            case "ANSWER_PHONE_CALLS": return "Ответ на звонки";
            default: return null;
        }
    }

    private void addKv(LinearLayout card, String k, String v) {
        if (card.getChildCount() > 0) card.addView(Cards.divider(ctx, 16));
        card.addView(Comp.kv(ctx, k, v));
    }

    private View linkRow(String text, final Runnable r) {
        LinearLayout row = UI.row(ctx);
        row.setPadding(UI.dp(16), 0, UI.dp(12), 0);
        UI.press(row, 0x00000000, 0);
        row.addView(UI.tv(ctx, text, 15.5f, T.accent, 1), UI.weight(UI.WRAP, 1));
        row.addView(UI.icon(ctx, Icons.CHEV_R, T.accent, 22));
        row.setLayoutParams(new LinearLayout.LayoutParams(-1, UI.dp(52)));
        row.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { r.run(); } });
        return row;
    }

    private void loadStats(final LinearLayout bars) {
        App.io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final Models.RatingStats r = Api.ratingStats(pkg);
                    App.main.post(new Runnable() {
                        @Override public void run() {
                            if (!alive) return;
                            int max = 0;
                            for (int n : r.counts) max = Math.max(max, n);
                            if (max == 0) return;
                            bars.removeAllViews();
                            for (int star = 5; star >= 1; star--) {
                                int n = r.counts[star - 1];
                                LinearLayout row = UI.row(ctx);
                                row.addView(UI.tv(ctx, String.valueOf(star), 12, T.text2, 1), UI.lp(14, UI.WRAP));
                                LinearLayout track = UI.row(ctx);
                                track.setBackground(UI.shape(T.surface2, 4));
                                View fill = new View(ctx);
                                fill.setBackground(UI.shape(T.accent, 4));
                                track.addView(fill, new LinearLayout.LayoutParams(0, -1, Math.max(0.0001f, n)));
                                track.addView(new View(ctx), new LinearLayout.LayoutParams(0, -1, Math.max(0.0001f, max - n)));
                                row.addView(track, UI.lp(0, 7, 8, 0, 0, 0));
                                ((LinearLayout.LayoutParams) track.getLayoutParams()).weight = 1;
                                TextView cnt = UI.tv(ctx, Util.count(n), 11.5f, T.text2, 0);
                                cnt.setGravity(Gravity.END);
                                row.addView(cnt, UI.lp(46, UI.WRAP, 6, 0, 0, 0));
                                bars.addView(row, UI.lp(UI.MATCH, UI.WRAP, 0, 3, 0, 3));
                            }
                        }
                    });
                } catch (Throwable ignored) { }
            }
        });
    }

    private void loadReviews(final LinearLayout box, final StateView st) {
        App.io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final Models.Page<Models.Comment> p = Api.comments(pkg, "USEFUL_FIRST", 0, 3);
                    App.main.post(new Runnable() {
                        @Override public void run() {
                            if (!alive) return;
                            box.removeAllViews();
                            if (p.items.isEmpty()) {
                                box.addView(UI.tv(ctx, "Отзывов пока нет", 14, T.text2, 0), UI.lp(UI.WRAP, UI.WRAP, 4, 0, 0, 8));
                            }
                            for (Models.Comment m : p.items) box.addView(Comp.commentCard(ctx, m), UI.lp(UI.MATCH, UI.WRAP, 0, 0, 0, 10));
                            if (!p.items.isEmpty()) {
                                box.addView(UI.button(ctx, "Все отзывы", false, new View.OnClickListener() {
                                    @Override public void onClick(View v) { host.push(new ReviewsScreen(pkg, info.name, info.rating, info.votes)); }
                                }), UI.lp(UI.MATCH, 48, 0, 2, 0, 0));
                            }
                        }
                    });
                } catch (final Throwable t) {
                    App.main.post(new Runnable() {
                        @Override public void run() {
                            if (alive) st.error(Http.friendly(t), new Runnable() { @Override public void run() { loadReviews(box, st); } });
                        }
                    });
                }
            }
        });
    }

    private void loadSimilar(final String cat) {
        App.io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final Models.Page<Models.Brief> p = Api.search(cat, 0, 14);
                    App.main.post(new Runnable() {
                        @Override public void run() {
                            if (!alive) return;
                            List<Models.Brief> l = new ArrayList<>();
                            for (Models.Brief b : p.items) if (!b.pkg.equals(pkg)) l.add(b);
                            if (l.isEmpty()) return;
                            int at = Math.max(0, content.getChildCount() - 1);
                            content.addView(Comp.sectionTitle(ctx, "Ещё в категории «" + cat + "»", "Все", new Runnable() {
                                @Override public void run() { host.openSearch(cat); }
                            }), at);
                            content.addView(Comp.shelfRow(ctx, l, host), at + 1);
                        }
                    });
                } catch (Throwable ignored) { }
            }
        });
    }

    // ---------- кнопка установки ----------

    private void renderActions() {
        if (actionBox == null || info == null) return;
        renderCore();
        Installs.St st = Installs.get(pkg);
        boolean supported = info.minSdk <= 0 || info.minSdk <= Build.VERSION.SDK_INT;
        if (st.kind == Installs.SAVED) {
            // файл уже сохранён: повторно предлагать «Скачать» бессмысленно, вместо этого — перейти к нему
            actionBox.addView(actionLink("Открыть «Загрузки»", new Runnable() {
                @Override public void run() {
                    try {
                        ctx.startActivity(new android.content.Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                    } catch (Throwable t) { host.toast("Не удалось открыть «Загрузки»"); }
                }
            }));
            actionBox.addView(actionLink("Файлы загрузок", new Runnable() {
                @Override public void run() { host.push(new DownloadsScreen()); }
            }));
            if (supported && Build.VERSION.SDK_INT >= 29) {
                actionBox.addView(actionLink("Скачать ещё раз", new Runnable() {     // например, если файл уже удалили из «Загрузок»
                    @Override public void run() { DownloadService.save(ctx, info); }
                }));
            }
        } else if (st.kind == Installs.READY) {
            // файл уже скачан в кеш Витрины: показываем, где он лежит
            actionBox.addView(actionLink("Файлы загрузок", new Runnable() {
                @Override public void run() { host.push(new DownloadsScreen()); }
            }));
        } else if (!st.busy() && supported && Build.VERSION.SDK_INT >= 29) {
            actionBox.addView(actionLink("Скачать APK в «Загрузки»", new Runnable() {
                @Override public void run() { DownloadService.save(ctx, info); }
            }));
        }
    }

    private TextView actionLink(String text, final Runnable click) {
        TextView t = UI.tv(ctx, text, 14, T.accent, 1);
        t.setPadding(UI.dp(4), UI.dp(12), UI.dp(4), UI.dp(8));
        t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { click.run(); } });
        return t;
    }

    private void renderCore() {
        final Context c = ctx;
        Installs.St st = Installs.get(pkg);
        long inst = Util.installedVersion(c, pkg);
        if ((st.kind == Installs.READY || st.kind == Installs.INSTALLING) && inst >= info.versionCode && inst >= 0) {
            Installs.set(pkg, new Installs.St(Installs.IDLE));
            st = Installs.get(pkg);
            Installer.deleteRec(Installer.workDir(c, pkg));
        }
        boolean supported = info.minSdk <= 0 || info.minSdk <= Build.VERSION.SDK_INT;

        // Загрузка идёт: прогресс приходит несколько раз в секунду. Показываем его, только обновляя текст и полосу:
        // кнопка «Отмена» остаётся той же самой, поэтому нажатие не теряется между перерисовками.
        if ((st.kind == Installs.PREPARING || st.kind == Installs.DOWNLOADING) && dlLabel != null) {
            int pct = st.percent();
            dlLabel.setText(dlText(st, pct));
            paintDlBar(st, pct);
            return;
        }
        dlLabel = null; dlBar = null; dlBarFill = null; dlProgress = null;
        actionBox.removeAllViews();

        if (st.kind == Installs.PREPARING || st.kind == Installs.DOWNLOADING) {
            int pct = st.percent();
            LinearLayout top = UI.row(c);
            dlLabel = UI.tv(c, dlText(st, pct), 14.5f, T.text, 1);
            top.addView(dlLabel, UI.weight(UI.WRAP, 1));
            top.addView(UI.button(c, "Отмена", false, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Installs.cancel(pkg);
                    v.setEnabled(false);
                    ((TextView) v).setText("Отмена…");   // сразу видно, что нажатие сработало
                }
            }));
            actionBox.addView(top);
            LinearLayout bar = UI.row(c);
            bar.setBackground(UI.shape(T.surface2, 4));
            dlBarFill = new View(c);
            dlBarFill.setBackground(UI.shape(T.accent, 4));
            bar.addView(dlBarFill, new LinearLayout.LayoutParams(0, -1, Math.max(1, pct)));
            bar.addView(new View(c), new LinearLayout.LayoutParams(0, -1, Math.max(1, 100 - Math.max(0, pct))));
            dlBar = bar;
            dlProgress = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
            dlProgress.setIndeterminate(true);
            dlProgress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(T.accent));
            actionBox.addView(bar, UI.lp(UI.MATCH, 8, 0, 8, 0, 4));
            actionBox.addView(dlProgress, UI.lp(UI.MATCH, 8, 0, 8, 0, 4));
            paintDlBar(st, pct);
            return;
        }
        if (st.kind == Installs.INSTALLING) {
            LinearLayout top = UI.row(c);
            top.addView(UI.tv(c, st.msg.isEmpty() ? "Установка…" : st.msg, 15, T.text, 1), UI.weight(UI.WRAP, 1));
            top.addView(UI.button(c, "Отмена", false, new View.OnClickListener() {
                @Override public void onClick(View v) { Installer.cancelInstall(ctx, pkg); }
            }));
            actionBox.addView(top);
            actionBox.addView(UI.tv(c, "Если диалог не появился, проверьте уведомления.", 12.5f, T.text2, 0), UI.lp(UI.WRAP, UI.WRAP, 0, 4, 0, 0));
            return;
        }
        if (st.kind == Installs.READY) {
            actionBox.addView(UI.tv(c, "Файл скачан", 13, T.text2, 0), UI.lp(UI.WRAP, UI.WRAP, 0, 0, 0, 8));
            actionBox.addView(wide(UI.button(c, "Установить", true, new View.OnClickListener() {
                @Override public void onClick(View v) { installReady(); }
            })));
            return;
        }
        if (st.kind == Installs.SAVED) {
            actionBox.addView(UI.tv(c, "Сохранено: " + st.msg, 13.5f, T.ok, 0), UI.lp(UI.WRAP, UI.WRAP, 0, 0, 0, 8));
        }
        if (st.kind == Installs.FAILED) {
            actionBox.addView(UI.tv(c, st.msg, 13.5f, T.danger, 0), UI.lp(UI.WRAP, UI.WRAP, 0, 0, 0, 8));
        }
        if (!supported) {
            TextView t = UI.tv(c, "Требуется " + Util.androidName(info.minSdk) + " или новее", 14, T.text2, 1);
            t.setGravity(Gravity.CENTER);
            t.setBackground(UI.shape(T.surface2, 14));
            actionBox.addView(t, UI.lp(UI.MATCH, 48));
            return;
        }
        if (inst < 0) {
            actionBox.addView(wide(UI.button(c, "Установить" + (info.fileSize > 0 ? " · " + Util.size(info.fileSize) : ""), true, new View.OnClickListener() {
                @Override public void onClick(View v) { install(); }
            })));
        } else if (info.versionCode > inst) {
            String cur = Util.installedVersionName(c, pkg);
            actionBox.addView(UI.tv(c, "Установлена " + cur + " → доступна " + info.versionName, 13, T.text2, 0), UI.lp(UI.WRAP, UI.WRAP, 0, 0, 0, 8));
            LinearLayout r = UI.row(c);
            r.addView(UI.button(c, "Обновить", true, new View.OnClickListener() {
                @Override public void onClick(View v) { install(); }
            }), UI.weight(UI.WRAP, 1));
            r.addView(UI.button(c, "Открыть", false, new View.OnClickListener() {
                @Override public void onClick(View v) { openInstalled(); }
            }), UI.lp(0, UI.WRAP, 10, 0, 0, 0));
            ((LinearLayout.LayoutParams) r.getChildAt(1).getLayoutParams()).weight = 1;
            actionBox.addView(r);
        } else {
            LinearLayout r = UI.row(c);
            r.addView(UI.button(c, "Открыть", true, new View.OnClickListener() {
                @Override public void onClick(View v) { openInstalled(); }
            }), UI.weight(UI.WRAP, 1));
            r.addView(UI.button(c, "Удалить", false, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    ctx.startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg)));
                }
            }), UI.lp(0, UI.WRAP, 10, 0, 0, 0));
            ((LinearLayout.LayoutParams) r.getChildAt(1).getLayoutParams()).weight = 1;
            actionBox.addView(UI.tv(c, "Установлена актуальная версия " + Util.installedVersionName(c, pkg), 13, T.text2, 0), UI.lp(UI.WRAP, UI.WRAP, 0, 0, 0, 8));
            actionBox.addView(r);
        }
    }

    private static String dlText(Installs.St st, int pct) {
        return st.kind == Installs.PREPARING ? "Подготовка…"
                : "Загрузка" + (pct >= 0 ? " " + pct + "%" : "") + (st.total > 0 ? " · " + Util.size(st.done) + " из " + Util.size(st.total) : "");
    }

    /** Полоса загрузки: заполнение по процентам или бегущая, пока процент неизвестен. */
    private void paintDlBar(Installs.St st, int pct) {
        boolean determinate = pct >= 0 && st.kind == Installs.DOWNLOADING;
        if (dlBar != null) dlBar.setVisibility(determinate ? View.VISIBLE : View.GONE);
        if (dlProgress != null) dlProgress.setVisibility(determinate ? View.GONE : View.VISIBLE);
        if (determinate && dlBar != null && dlBarFill != null) {
            LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) dlBarFill.getLayoutParams();
            p.weight = Math.max(1, pct);
            dlBarFill.setLayoutParams(p);
            View rest = ((LinearLayout) dlBar).getChildAt(1);
            LinearLayout.LayoutParams q = (LinearLayout.LayoutParams) rest.getLayoutParams();
            q.weight = Math.max(1, 100 - pct);
            rest.setLayoutParams(q);
        }
    }

    private View wide(TextView b) {
        b.setLayoutParams(new LinearLayout.LayoutParams(-1, UI.dp(48)));
        return b;
    }

    private void install() {
        if (!MainActivity.canInstall(ctx)) { MainActivity.askInstallPermission(host.activity()); return; }
        DownloadService.start(ctx, info);
    }

    private void installReady() {
        if (!MainActivity.canInstall(ctx)) { MainActivity.askInstallPermission(host.activity()); return; }
        Installer.commitReady(ctx, pkg, info.name);
    }

    private void openInstalled() {
        Intent i = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) { host.toast("Не удалось открыть приложение"); return; }
        ctx.startActivity(i);
    }

    @Override public void onChange(String p, Installs.St st) {
        if (!alive || !p.equals(pkg)) return;
        if (st.kind == Installs.SUCCESS) { Updates.removeUpdated(pkg); host.setBadge(Updates.updates.size()); }
        renderActions();
    }

    @Override void onShow() {
        Installs.add(this);
        renderActions();
        if (Installs.get(pkg).kind == Installs.SAVED) checkSavedStillThere();
    }

    /** Файл могли удалить из «Загрузок» (в «Файлах загрузок» или другим приложением): тогда «Сохранено» больше не показываем. */
    private void checkSavedStillThere() {
        final Context c = ctx;
        App.io.execute(new Runnable() {
            @Override public void run() {
                java.util.List<String> mine = Prefs.savedNamesFor(pkg);
                java.util.Set<String> there = DownloadsScreen.savedNames(c);
                boolean any = false;
                for (String n : mine) if (there.contains(n)) any = true;
                if (!any && Installs.get(pkg).kind == Installs.SAVED) Installs.set(pkg, new Installs.St(Installs.IDLE));
            }
        });
    }
    @Override void onHide() { Installs.remove(this); }
    @Override void onDestroy() { alive = false; Installs.remove(this); }
}
