package app.vitrina;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public class UI {
    static final int MATCH = -1, WRAP = -2;

    static int dp(float v) { return Math.round(v * App.density); }

    static int alpha(int c, float a) { return (c & 0x00FFFFFF) | (((int) (a * 255)) << 24); }

    static GradientDrawable shape(int fill, float rDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(rDp));
        return g;
    }

    static GradientDrawable stroke(int fill, int line, float rDp) {
        GradientDrawable g = shape(fill, rDp);
        g.setStroke(Math.max(1, dp(1)), line);
        return g;
    }

    /** Фон со скруглением и волной при нажатии. */
    static void press(View v, int fill, float rDp) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(alpha(T.text, 0.10f)), shape(fill, rDp), shape(0xFF000000, rDp)));
        v.setClickable(true);
    }

    static void pressStroke(View v, int fill, int line, float rDp) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(alpha(T.text, 0.10f)), stroke(fill, line, rDp), shape(0xFF000000, rDp)));
        v.setClickable(true);
    }

    static TextView tv(Context c, String s, float sp, int color, int weight) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp * App.uiScale);
        t.setTextColor(color);
        if (weight == 1) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        else if (weight == 2) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }

    static TextView line(Context c, String s, float sp, int color, int weight) {
        TextView t = tv(c, s, sp, color, weight);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** w/h: >=0 — dp, отрицательные — MATCH/WRAP. Отступы в dp. */
    static LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w >= 0 ? dp(w) : w, h >= 0 ? dp(h) : h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    static LinearLayout.LayoutParams lp(int w, int h) { return lp(w, h, 0, 0, 0, 0); }

    static LinearLayout.LayoutParams weight(int h, float wt) {
        return new LinearLayout.LayoutParams(0, h >= 0 ? dp(h) : h, wt);
    }

    static ImageView icon(Context c, int type, int color, int sizeDp) {
        ImageView v = new ImageView(c);
        v.setImageDrawable(Icons.get(type, color));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return v;
    }

    /** Иконка-кнопка 48×48 с круглой волной. */
    static FrameLayout iconBtn(Context c, int type, int color, View.OnClickListener l) {
        FrameLayout f = new FrameLayout(c);
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        f.setContentDescription(describe(type));
        ImageView i = new ImageView(c);
        i.setImageDrawable(Icons.get(type, color));
        f.addView(i, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        press(f, 0x00000000, 24);
        f.setOnClickListener(l);
        return f;
    }

    static String describe(int type) {
        switch (type) {
            case Icons.BACK: return "Назад";
            case Icons.CLOSE: return "Закрыть";
            case Icons.HOME: return "На главную";
            case Icons.SEARCH: return "Поиск";
            case Icons.REFRESH: return "Обновить";
            case Icons.SHARE: return "Поделиться";
            case Icons.BOOKMARK: return "Добавить в избранное";
            case Icons.BOOKMARK_FILLED: return "Убрать из избранного";
            case Icons.ARROW_UL: return "Подставить в строку поиска";
            default: return null;
        }
    }

    static void roundClip(View v, final float rDp) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(rDp));
            }
        });
        v.setClipToOutline(true);
    }

    static ImageView appIcon(Context c, int sizeDp, float rDp) {
        ImageView v = new ImageView(c);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v.setBackground(shape(T.surface2, rDp));
        roundClip(v, rDp);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return v;
    }

    static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(T.outline);
        v.setLayoutParams(new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(1))));
        return v;
    }

    static TextView chip(Context c, String s, boolean selected, View.OnClickListener l) {
        TextView t = tv(c, s, 14, selected ? T.accent : T.text, 1);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), 0, dp(14), 0);
        if (selected) press(t, T.accentSoft, 10); else pressStroke(t, T.surface, T.outline, 10);
        t.setOnClickListener(l);
        return t;
    }

    static TextView button(Context c, String s, boolean primary, View.OnClickListener l) {
        TextView t = tv(c, s, 15, primary ? T.onAccent : T.accent, 1);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(22), 0, dp(22), 0);
        t.setMinHeight(dp(48));
        press(t, primary ? T.accent : T.accentSoft, 14);
        t.setOnClickListener(l);
        return t;
    }

    static View space(Context c, int hDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(MATCH, dp(hDp)));
        return v;
    }
}
