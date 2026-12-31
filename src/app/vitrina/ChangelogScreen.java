package app.vitrina;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class ChangelogScreen extends Screen {
    @Override View build(final Context c) {
        LinearLayout root = UI.col(c);
        root.addView(Comp.topBar(c, "Список изменений", new Runnable() { @Override public void run() { host.pop(); } }));
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = UI.col(c);
        col.setPadding(0, UI.dp(4), 0, UI.dp(32));
        sv.addView(col);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        String current = Util.installedVersionName(c, c.getPackageName());
        for (int i = 0; i < Changelog.ALL.length; i++) {
            col.addView(entry(c, Changelog.ALL[i], i == 0, Changelog.ALL[i].version.equals(current)),
                    UI.lp(UI.MATCH, UI.WRAP, 16, 0, 16, 10));
        }
        return root;
    }

    static View entry(final Context c, Changelog.Entry e, boolean expanded, boolean isCurrent) {
        final LinearLayout card = UI.col(c);
        card.setBackground(UI.shape(T.surface, 16));
        UI.roundClip(card, 16);

        LinearLayout head = UI.row(c);
        head.setPadding(UI.dp(16), UI.dp(14), UI.dp(12), UI.dp(14));
        UI.press(head, 0x00000000, 0);
        LinearLayout t = UI.col(c);
        LinearLayout line = UI.row(c);
        line.addView(UI.tv(c, e.version, 20, T.text, 2));
        if (isCurrent) {
            line.addView(UI.tv(c, "установлена", 12.5f, T.accent, 1), UI.lp(UI.WRAP, UI.WRAP, 10, 2, 0, 0));
        }
        t.addView(line);
        t.addView(UI.tv(c, e.date, 13, T.text2, 0), UI.lp(UI.WRAP, UI.WRAP, 0, 2, 0, 0));
        head.addView(t, UI.weight(UI.WRAP, 1));
        final ImageView chev = UI.icon(c, Icons.CHEV_D, T.text2, 22);
        head.addView(chev);
        card.addView(head);

        final LinearLayout body = UI.col(c);
        body.addView(Cards.divider(c, 0));
        body.addView(bodyView(c, e));
        body.setVisibility(expanded ? View.VISIBLE : View.GONE);
        chev.setRotation(expanded ? 180 : 0);
        card.addView(body);

        head.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean open = body.getVisibility() == View.VISIBLE;
                body.setVisibility(open ? View.GONE : View.VISIBLE);
                chev.setRotation(open ? 0 : 180);
                if (!Prefs.fast()) chev.animate().rotation(open ? 0 : 180).setDuration(150).start();
            }
        });
        return card;
    }

    /** Изменения версии, сгруппированные: «Новое», «Улучшено», «Исправлено». Без плашек — переносы не ломаются на крупном шрифте. */
    static LinearLayout bodyView(Context c, Changelog.Entry e) {
        LinearLayout body = UI.col(c);
        body.setPadding(UI.dp(16), UI.dp(4), UI.dp(16), UI.dp(14));
        int[] order = {Changelog.NEW, Changelog.IMP, Changelog.FIX};
        for (int tag : order) {
            boolean any = false;
            for (Object[] it : e.items) if ((Integer) it[0] == tag) any = true;
            if (!any) continue;
            int color = tag == Changelog.NEW ? T.accent : tag == Changelog.IMP ? T.ok : T.star;
            LinearLayout h = UI.row(c);
            View dot = new View(c);
            dot.setBackground(UI.shape(color, 4));
            h.addView(dot, UI.lp(8, 8));
            TextView lbl = UI.tv(c, Changelog.tagName(tag).toUpperCase(), 12, T.text2, 2);
            if (android.os.Build.VERSION.SDK_INT >= 21 && !T.retro) lbl.setLetterSpacing(0.08f);
            h.addView(lbl, UI.lp(UI.WRAP, UI.WRAP, 8, 0, 0, 0));
            body.addView(h, UI.lp(UI.MATCH, UI.WRAP, 0, 14, 0, 2));
            for (Object[] it : e.items) {
                if ((Integer) it[0] != tag) continue;
                TextView tx = UI.tv(c, (String) it[1], 14.5f, T.text, 0);
                tx.setLineSpacing(0, 1.15f);
                body.addView(tx, UI.lp(UI.MATCH, UI.WRAP, 16, 6, 0, 0));
            }
        }
        return body;
    }
}
