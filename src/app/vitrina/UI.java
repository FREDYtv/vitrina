package app.vitrina;

import android.app.PendingIntent;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

public class UI {
    static final int MATCH = -1, WRAP = -2;

    static int dp(float v) { return Math.round(v * App.density); }

    static int alpha(int c, float a) { return (c & 0x00FFFFFF) | (((int) (a * 255)) << 24); }

    /** Волна при нажатии — только современный стиль и Android 5.0+; в ретро-стиле и на старых версиях обычная подсветка. */
    private static boolean ripple() { return !T.retro && Build.VERSION.SDK_INT >= 21; }

    private static int pressed(int fill) { return fill == 0 ? alpha(T.accent, 0.30f) : T.mix(0xFF000000, fill, 0.25f); }

    static GradientDrawable shape(int fill, float rDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(T.r(rDp)));       // в ретро-стиле углы прямые: T.r() вернёт 0
        return g;
    }

    static GradientDrawable stroke(int fill, int line, float rDp) {
        GradientDrawable g = shape(fill, rDp);
        g.setStroke(Math.max(1, dp(1)), line);
        return g;
    }

    /** Фон с выделением при нажатии (волна в современном стиле, классическая подсветка в ретро и на старых версиях). */
    static void press(View v, int fill, float rDp) {
        if (ripple()) {
            v.setBackground(new RippleDrawable(ColorStateList.valueOf(alpha(T.text, 0.10f)), shape(fill, rDp), shape(0xFF000000, rDp)));
        } else {
            StateListDrawable sd = new StateListDrawable();
            sd.addState(new int[]{android.R.attr.state_pressed}, shape(pressed(fill), rDp));
            sd.addState(new int[]{android.R.attr.state_focused}, shape(pressed(fill), rDp));
            sd.addState(new int[]{}, shape(fill, rDp));
            v.setBackground(sd);
        }
        v.setClickable(true);
    }

    static void pressStroke(View v, int fill, int line, float rDp) {
        if (ripple()) {
            v.setBackground(new RippleDrawable(ColorStateList.valueOf(alpha(T.text, 0.10f)), stroke(fill, line, rDp), shape(0xFF000000, rDp)));
        } else {
            StateListDrawable sd = new StateListDrawable();
            sd.addState(new int[]{android.R.attr.state_pressed}, stroke(pressed(fill), T.accent, rDp));
            sd.addState(new int[]{android.R.attr.state_focused}, stroke(pressed(fill), T.accent, rDp));
            sd.addState(new int[]{}, stroke(fill, line, rDp));
            v.setBackground(sd);
        }
        v.setClickable(true);
    }

    static TextView tv(Context c, String s, float sp, int color, int weight) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp * App.uiScale);
        t.setTextColor(color);
        if (T.retro) {
            if (weight == 2) t.setTypeface(Typeface.DEFAULT_BOLD);      // в Android 4 не было Medium: обычный или жирный
        } else if (weight == 1) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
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

    /** Иконка-кнопка 48×48 с волной. */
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

    /** Скруглённая обрезка содержимого. В ретро-стиле углы прямые; до Android 5.0 (API 21) Outline не поддерживается. */
    static void roundClip(View v, final float rDp) {
        if (T.retro || Build.VERSION.SDK_INT < 21) return;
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
        if (T.retro) {
            // в Android 4 активная вкладка — синяя с белым текстом, остальные — серые
            TextView t = tv(c, s, 14, selected ? T.onAccent : T.text, 1);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(14), 0, dp(14), 0);
            if (selected) press(t, T.accent, 10); else pressStroke(t, T.surface2, T.outline, 10);
            t.setOnClickListener(l);
            return t;
        }
        TextView t = tv(c, s, 14, selected ? T.accent : T.text, 1);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), 0, dp(14), 0);
        if (selected) press(t, T.accentSoft, 10); else pressStroke(t, T.surface, T.outline, 10);
        t.setOnClickListener(l);
        return t;
    }

    static TextView button(Context c, String s, boolean primary, View.OnClickListener l) {
        int fill, fg;
        if (T.retro) {
            fill = primary ? T.accent : T.surface2;
            fg = primary ? T.onAccent : T.text;
        } else {
            fill = primary ? T.accent : T.accentSoft;
            fg = primary ? T.onAccent : T.accent;
        }
        TextView t = tv(c, s, 15, fg, 1);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(22), 0, dp(22), 0);
        t.setMinHeight(dp(48));
        press(t, fill, 14);
        t.setOnClickListener(l);
        return t;
    }

    /** Слушатель прокрутки, работающий на всех версиях Android (View.setOnScrollChangeListener появился только в API 23). */
    static void onScroll(View v, final Runnable r) {
        v.getViewTreeObserver().addOnScrollChangedListener(new ViewTreeObserver.OnScrollChangedListener() {
            @Override public void onScrollChanged() { r.run(); }
        });
    }

    /** Цвет крутящегося индикатора (API 21+; на старых версиях остаётся системный). */
    static void progressTint(ProgressBar pb) {
        if (Build.VERSION.SDK_INT >= 21) pb.setIndeterminateTintList(ColorStateList.valueOf(T.accent));
    }

    /** Флаг неизменяемого PendingIntent: с Android 6.0 (API 23) он обязателен, на старых не нужен. */
    static int piImmutable() { return Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0; }

    /** Флаг изменяемого PendingIntent: с Android 12 (API 31) он обязателен для установщика, на старых не нужен. */
    static int piMutable() { return Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0; }

    static View space(Context c, int hDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(MATCH, dp(hDp)));
        return v;
    }
}
