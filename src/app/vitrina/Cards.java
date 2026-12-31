package app.vitrina;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Карточки со строками и тонкими разделителями — основа экранов настроек и «О приложении». */
public class Cards {
    static View group(Context c, String text) {
        // в ретро-стиле заголовки разделов — синие, как вкладки Android 4
        TextView t = UI.tv(c, text.toUpperCase(), T.retro ? 13 : 12, T.retro ? T.accent : T.text2, 2);
        if (!T.retro && Build.VERSION.SDK_INT >= 21) t.setLetterSpacing(0.06f);
        t.setPadding(UI.dp(24), UI.dp(22), UI.dp(24), UI.dp(8));
        return t;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = UI.col(c);
        // в ретро-стиле — прямоугольные панели с тонкой рамкой, как в Holo
        l.setBackground(T.retro ? UI.stroke(T.surface, T.outline, 16) : UI.shape(T.surface, 16));
        UI.roundClip(l, 16);
        l.setLayoutParams(UI.lp(UI.MATCH, UI.WRAP, 16, 0, 16, 0));
        return l;
    }

    static View divider(Context c, int insetDp) {
        View d = new View(c);
        d.setBackgroundColor(T.outline);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, UI.dp(1) / 2 + 1));
        lp.leftMargin = UI.dp(insetDp);
        d.setLayoutParams(lp);
        return d;
    }

    /** Плоский значок без подложки: строгий минимализм. */
    static View tile(Context c, int icon) {
        FrameLayout f = new FrameLayout(c);
        f.addView(UI.icon(c, icon, T.text2, 24), new FrameLayout.LayoutParams(UI.dp(24), UI.dp(24), Gravity.CENTER));
        f.setLayoutParams(new LinearLayout.LayoutParams(UI.dp(32), UI.dp(38)));
        return f;
    }

    static View colorTile(Context c, int color) {
        FrameLayout f = new FrameLayout(c);
        View dot = new View(c);
        dot.setBackground(UI.shape(color, 10));
        f.addView(dot, new FrameLayout.LayoutParams(UI.dp(20), UI.dp(20), Gravity.CENTER));
        f.setLayoutParams(new LinearLayout.LayoutParams(UI.dp(32), UI.dp(38)));
        return f;
    }

    static View chevron(Context c) { return UI.icon(c, Icons.CHEV_R, T.text2, 20); }

    static View value(Context c, String v) {
        LinearLayout r = UI.row(c);
        TextView t = UI.line(c, v, 14, T.text2, 0);
        t.setMaxWidth(UI.dp(150));
        r.addView(t);
        r.addView(chevron(c));
        r.setTag(v);            // row() может перенести значение под пояснение, если пояснение длинное
        return r;
    }

    static CompoundButton toggle(Context c, boolean on, CompoundButton.OnCheckedChangeListener l) {
        if (T.retro || Build.VERSION.SDK_INT < 23) {
            // Android 4: привычная галочка (и до Android 6.0 не было возможностей перекрасить Switch)
            CheckBox cb = new CheckBox(c);
            cb.setChecked(on);
            cb.setOnCheckedChangeListener(l);
            return cb;
        }
        Switch s = new Switch(c);
        int[][] st = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(st, new int[]{T.accent, T.dark ? 0xFF8A8F99 : 0xFFF2F2F2}));
        s.setTrackTintList(new ColorStateList(st, new int[]{UI.alpha(T.accent, 0.45f), UI.alpha(T.text2, 0.45f)}));
        s.setChecked(on);
        s.setOnCheckedChangeListener(l);
        return s;
    }

    /** Строка карточки: плитка со значком, заголовок, пояснение, виджет справа. Разделитель ставится сам. */
    static View row(Context c, LinearLayout card, View leading, String title, String sub, View trailing, final Runnable click) {
        if (card.getChildCount() > 0) card.addView(divider(c, leading != null ? 62 : 16));
        LinearLayout r = UI.row(c);
        r.setPadding(UI.dp(16), UI.dp(12), UI.dp(14), UI.dp(12));
        r.setMinimumHeight(UI.dp(62));
        if (leading != null) r.addView(leading);
        LinearLayout t = UI.col(c);
        t.addView(UI.tv(c, title, 16, T.text, 0));
        if (sub != null && !sub.isEmpty()) {
            TextView s = UI.tv(c, sub, 13, T.text2, 0);
            s.setLineSpacing(0, 1.12f);
            t.addView(s, UI.lp(UI.MATCH, UI.WRAP, 0, 2, 0, 0));
        }
        // Длинное пояснение + значение справа = узкий столбик текста. Тогда значение уходит под пояснение, справа остаётся стрелка
        if (trailing != null && trailing.getTag() instanceof String && sub != null && sub.length() > 34) {
            TextView val = UI.tv(c, (String) trailing.getTag(), 14, T.accent, 1);
            t.addView(val, UI.lp(UI.WRAP, UI.WRAP, 0, 6, 0, 0));
            trailing = chevron(c);
        }
        r.addView(t, UI.lp(0, UI.WRAP, leading != null ? 14 : 0, 0, 8, 0));
        ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        if (trailing != null) r.addView(trailing);
        if (click != null) {
            UI.press(r, 0x00000000, 0);
            r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { click.run(); } });
        } else if (trailing instanceof CompoundButton) {
            final CompoundButton sw = (CompoundButton) trailing;
            UI.press(r, 0x00000000, 0);
            r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { sw.toggle(); } });
        }
        card.addView(r);
        return r;
    }

    static View row(Context c, LinearLayout card, int icon, String title, String sub, View trailing, Runnable click) {
        return row(c, card, tile(c, icon), title, sub, trailing, click);
    }
}
