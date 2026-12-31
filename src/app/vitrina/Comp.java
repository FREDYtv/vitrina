package app.vitrina;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Повторно используемые блоки интерфейса. */
public class Comp {
    static View appRow(Context c, Models.Brief a, final Runnable onClick) {
        LinearLayout r = UI.row(c);
        r.setPadding(UI.dp(16), UI.dp(10), UI.dp(16), UI.dp(10));
        UI.press(r, 0x00000000, 0);
        r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { onClick.run(); } });
        ImageView ic = UI.appIcon(c, 56, 14);
        Img.icon(ic, a.icon);
        r.addView(ic);
        LinearLayout t = UI.col(c);
        t.addView(UI.line(c, a.name, 16, T.text, 1));
        if (!a.desc.isEmpty()) t.addView(UI.line(c, a.desc, 13, T.text2, 0), UI.lp(UI.MATCH, UI.WRAP, 0, 1, 0, 0));
        LinearLayout meta = UI.row(c);
        if (a.rating > 0) {
            meta.addView(UI.icon(c, Icons.STAR, T.star, 13));
            meta.addView(UI.tv(c, " " + Util.rating(a.rating), 12.5f, T.text2, 1));
        }
        if (!a.downloads.isEmpty()) {
            meta.addView(UI.tv(c, (a.rating > 0 ? "  ·  " : "") + a.downloads, 12.5f, T.text2, 0));
        }
        if (Util.installedVersion(c, a.pkg) >= 0) {
            meta.addView(UI.tv(c, "  ·  Установлено", 12.5f, T.accent, 1));
        }
        t.addView(meta, UI.lp(UI.MATCH, UI.WRAP, 0, 3, 0, 0));
        r.addView(t, UI.lp(0, UI.WRAP, 14, 0, 0, 0));
        ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        return r;
    }

    static View shelfCard(Context c, Models.Brief a, final Runnable onClick) {
        LinearLayout col = UI.col(c);
        col.setPadding(UI.dp(6), UI.dp(6), UI.dp(6), UI.dp(6));
        UI.press(col, 0x00000000, 12);
        col.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { onClick.run(); } });
        ImageView ic = UI.appIcon(c, 72, 18);
        Img.icon(ic, a.icon);
        col.addView(ic);
        TextView n = UI.tv(c, a.name, 12.5f, T.text, 1);
        n.setMaxLines(2);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(n, UI.lp(UI.MATCH, UI.WRAP, 0, 8, 0, 0));
        if (a.rating > 0) {
            LinearLayout m = UI.row(c);
            m.addView(UI.icon(c, Icons.STAR, T.star, 11));
            m.addView(UI.tv(c, " " + Util.rating(a.rating), 11.5f, T.text2, 0));
            col.addView(m, UI.lp(UI.WRAP, UI.WRAP, 0, 2, 0, 0));
        }
        col.setLayoutParams(new LinearLayout.LayoutParams(UI.dp(96), UI.WRAP));
        return col;
    }

    static View stars(Context c, int n, int sizeDp) {
        LinearLayout r = UI.row(c);
        for (int i = 1; i <= 5; i++) r.addView(UI.icon(c, Icons.STAR, i <= n ? T.star : T.outline, sizeDp));
        return r;
    }

    static View sectionTitle(Context c, String title, String action, final Runnable onAction) {
        LinearLayout r = UI.row(c);
        r.setPadding(UI.dp(16), UI.dp(20), UI.dp(8), UI.dp(6));
        TextView t = UI.tv(c, title, 19, T.text, 2);
        r.addView(t, UI.weight(UI.WRAP, 1));
        if (action != null) {
            TextView a = UI.tv(c, action, 14, T.accent, 1);
            a.setPadding(UI.dp(10), UI.dp(8), UI.dp(10), UI.dp(8));
            UI.press(a, 0x00000000, 16);
            a.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { onAction.run(); } });
            r.addView(a);
        }
        return r;
    }

    /** Надпись на кнопке каталога (её же обновляет вкладка «Поиск» после смены каталога в настройках). */
    static String catalogLabel(boolean compact) {
        boolean tv = Prefs.catalogTv();
        return compact ? (tv ? "ТВ" : "Тел.") : "Каталог: " + (tv ? "ТВ" : "Смартфон");
    }

    /** Кнопка «Каталог: Смартфон / ТВ»: быстро переключает каталог, не заходя в настройки и не закрывая поиск. */
    static TextView catalogChip(final Context c, final Host host, final boolean compact) {
        final TextView[] ref = new TextView[1];
        ref[0] = UI.chip(c, catalogLabel(compact), true, new View.OnClickListener() {
            @Override public void onClick(View v) {
                final String[] items = {"Приложения для телефона", "Приложения для ТВ"};
                new android.app.AlertDialog.Builder(c).setTitle("Каталог")
                        .setSingleChoiceItems(items, Prefs.tv() ? 1 : 0, new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int which) {
                                d.dismiss();
                                if ((which == 1) == Prefs.tv()) return;
                                Prefs.setTv(which == 1);
                                ref[0].setText(catalogLabel(compact));
                                host.catalogChanged();
                            }
                        }).show();
            }
        });
        return ref[0];
    }

    static View topBar(Context c, String title, final Runnable onBack, View... right) {
        LinearLayout r = UI.row(c);
        r.setLayoutParams(new LinearLayout.LayoutParams(UI.MATCH, UI.dp(56)));
        r.setPadding(UI.dp(4), 0, UI.dp(4), 0);
        View back = UI.iconBtn(c, Icons.BACK, T.text, new View.OnClickListener() {
            @Override public void onClick(View v) { onBack.run(); }
        });
        r.addView(back);
        TextView t = UI.line(c, title, 19, T.text, 2);
        r.addView(t, UI.weight(UI.WRAP, 1));
        for (View v : right) r.addView(v);
        View home = homeBtn(c, back);
        if (home != null) r.addView(home);
        return r;
    }

    /**
     * Кнопка «на главную»: появляется, когда поверх вкладок открыто две страницы и больше (например, цепочка похожих приложений).
     * Долгое нажатие на стрелку «назад» делает то же самое. Если страниц меньше двух — возвращает null.
     */
    static View homeBtn(Context c, View back) {
        if (!(c instanceof Host) || ((Host) c).depth() < 2) return null;
        final Host h = (Host) c;
        if (back != null) {
            back.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) { h.home(); return true; }
            });
        }
        return UI.iconBtn(c, Icons.HOME, T.text, new View.OnClickListener() {
            @Override public void onClick(View v) { h.home(); }
        });
    }

    static View kv(Context c, String k, String v) {
        LinearLayout r = UI.row(c);
        r.setPadding(UI.dp(16), UI.dp(12), UI.dp(16), UI.dp(12));
        r.setGravity(Gravity.TOP);
        r.addView(UI.tv(c, k, 14, T.text2, 0), UI.weight(UI.WRAP, 0.38f));
        TextView vv = UI.tv(c, v, 14.5f, T.text, 0);
        vv.setTextIsSelectable(!Prefs.isTv());          // на ТВ выделяемый текст перехватывает стрелки пульта
        r.addView(vv, UI.weight(UI.WRAP, 0.62f));
        return r;
    }

    /** Многострочный текст со сворачиванием и кнопкой «Ещё». */
    static View expandable(final Context c, String text, final int collapsedLines, float sp, int color) {
        final LinearLayout box = UI.col(c);
        final TextView t = UI.tv(c, text, sp, color, 0);
        t.setLineSpacing(0, 1.18f);
        t.setMaxLines(collapsedLines);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        box.addView(t);
        final TextView more = UI.tv(c, "Читать полностью", 14, T.accent, 1);
        more.setPadding(0, UI.dp(8), UI.dp(12), UI.dp(4));
        more.setVisibility(View.GONE);
        box.addView(more);
        final boolean[] open = {false};
        more.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                open[0] = !open[0];
                t.setMaxLines(open[0] ? Integer.MAX_VALUE : collapsedLines);
                more.setText(open[0] ? "Свернуть" : "Читать полностью");
            }
        });
        t.post(new Runnable() {
            @Override public void run() {
                if (t.getLayout() != null && (t.getLayout().getLineCount() > collapsedLines
                        || t.getLayout().getEllipsisCount(Math.max(0, t.getLineCount() - 1)) > 0)) {
                    more.setVisibility(View.VISIBLE);
                }
            }
        });
        return box;
    }

    private static View card(Context c, final Models.Brief b, final Host h) {
        return shelfCard(c, b, new Runnable() { @Override public void run() { h.openApp(b, b.pkg); } });
    }

    static View shelfRow(Context c, java.util.List<Models.Brief> list, final Host h) {
        android.widget.HorizontalScrollView hs = new FitRow(c);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = UI.row(c);
        r.setGravity(Gravity.TOP);
        r.setPadding(UI.dp(10), 0, UI.dp(10), 0);
        boolean two = Prefs.twoRows() && list.size() > 4;     // в две строки, если есть что показать
        for (int i = 0; i < list.size(); i += two ? 2 : 1) {
            if (!two) { r.addView(card(c, list.get(i), h)); continue; }
            LinearLayout col = UI.col(c);
            col.setTag("col");
            col.addView(card(c, list.get(i), h));
            if (i + 1 < list.size()) {
                View second = card(c, list.get(i + 1), h);
                ((LinearLayout.LayoutParams) second.getLayoutParams()).topMargin = UI.dp(6);
                col.addView(second);
            }
            r.addView(col);
        }
        hs.addView(r);
        return hs;
    }

    static View commentCard(Context c, Models.Comment m) {
        LinearLayout card = UI.col(c);
        card.setPadding(UI.dp(16), UI.dp(14), UI.dp(16), UI.dp(14));
        card.setBackground(UI.shape(T.surface, 16));

        LinearLayout head = UI.row(c);
        String who = m.author.isEmpty() ? "Пользователь" : m.author;
        float hue = Math.abs(who.hashCode()) % 360;
        int tone = android.graphics.Color.HSVToColor(new float[]{hue, 0.50f, T.dark ? 0.95f : 0.62f});
        TextView av = UI.tv(c, who.substring(0, 1).toUpperCase(), 17, tone, 2);
        av.setGravity(Gravity.CENTER);
        av.setBackground(UI.shape(T.mix(tone, T.surface, 0.20f), 20));
        head.addView(av, new LinearLayout.LayoutParams(UI.dp(40), UI.dp(40)));
        LinearLayout nm = UI.col(c);
        nm.addView(UI.line(c, who, 15, T.text, 1));
        nm.addView(UI.line(c, Util.date(m.date), 12, T.text2, 0), UI.lp(UI.MATCH, UI.WRAP, 0, 1, 0, 0));
        head.addView(nm, UI.lp(0, UI.WRAP, 12, 0, 8, 0));
        ((LinearLayout.LayoutParams) nm.getLayoutParams()).weight = 1;
        head.addView(stars(c, m.stars, 14));
        card.addView(head);

        if (!m.text.isEmpty()) card.addView(expandable(c, m.text.trim(), 7, 14.5f, T.text), UI.lp(UI.MATCH, UI.WRAP, 0, 12, 0, 0));

        if (m.likes > 0) {
            TextView pill = UI.tv(c, "Полезно · " + m.likes, 12, T.text2, 1);
            pill.setPadding(UI.dp(10), UI.dp(4), UI.dp(10), UI.dp(4));
            pill.setBackground(UI.shape(T.surface2, 8));
            card.addView(pill, UI.lp(UI.WRAP, UI.WRAP, 0, 12, 0, 0));
        }

        if (!m.devReply.isEmpty()) {
            LinearLayout box = UI.row(c);
            box.setGravity(Gravity.TOP);
            box.setBackground(UI.shape(T.surface2, 10));
            View bar = new View(c);
            bar.setBackground(UI.shape(T.accent, 2));
            box.addView(bar, UI.lp(3, UI.MATCH, 12, 12, 0, 12));
            LinearLayout col = UI.col(c);
            LinearLayout t = UI.row(c);
            t.addView(UI.tv(c, "Ответ разработчика", 12.5f, T.accent, 2));
            if (!m.devDate.isEmpty()) t.addView(UI.tv(c, "  ·  " + Util.date(m.devDate), 12, T.text2, 0));
            col.addView(t);
            TextView rt = UI.tv(c, m.devReply.trim(), 14, T.text, 0);
            rt.setLineSpacing(0, 1.15f);
            col.addView(rt, UI.lp(UI.MATCH, UI.WRAP, 0, 4, 0, 0));
            box.addView(col, UI.lp(0, UI.WRAP, 10, 10, 12, 12));
            ((LinearLayout.LayoutParams) col.getLayoutParams()).weight = 1;
            card.addView(box, UI.lp(UI.MATCH, UI.WRAP, 0, 12, 0, 0));
        }
        return card;
    }
}
