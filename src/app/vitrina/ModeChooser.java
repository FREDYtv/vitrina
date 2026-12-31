package app.vitrina;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Первый запуск: «Смартфон или телевизор?». Работает и пальцем, и пультом. */
final class ModeChooser extends FrameLayout {
    interface Callback { void picked(int mode); }

    private View defaultCard;

    ModeChooser(Context c, boolean tvDevice, final Callback cb) {
        super(c);
        setBackgroundColor(T.bg);
        setClickable(true);                    // экран выбора перекрывает всё: касания не должны проходить вниз
        ScrollView sv = new ScrollView(c);
        sv.setFillViewport(true);
        LinearLayout col = UI.col(c);
        col.setGravity(Gravity.CENTER);
        col.setPadding(UI.dp(24), UI.dp(24), UI.dp(24), UI.dp(24));
        sv.addView(col, new FrameLayout.LayoutParams(-1, -2));
        addView(sv, new FrameLayout.LayoutParams(-1, -1));

        ImageView logo = new ImageView(c);
        Drawable ic = null;
        try { ic = c.getResources().getDrawable(R.mipmap.ic_launcher); } catch (Throwable ignored) { }
        if (ic != null) logo.setImageDrawable(ic);
        col.addView(logo, new LinearLayout.LayoutParams(UI.dp(88), UI.dp(88)));

        TextView title = UI.tv(c, "Где вы пользуетесь Витриной?", 26, T.text, 2);
        title.setGravity(Gravity.CENTER);
        col.addView(title, UI.lp(UI.WRAP, UI.WRAP, 0, 18, 0, 0));
        TextView sub = UI.tv(c, "Выберите, как показывать интерфейс. Это можно изменить позже в настройках.", 14, T.text2, 0);
        sub.setGravity(Gravity.CENTER);
        col.addView(sub, UI.lp(UI.WRAP, UI.WRAP, 0, 8, 0, 22));

        boolean wide = c.getResources().getConfiguration().screenWidthDp >= 560;
        LinearLayout cards = wide ? UI.row(c) : UI.col(c);
        cards.setGravity(Gravity.CENTER);
        View phone = card(c, false, "Смартфон", "Сенсорное управление", cb);
        View tv = card(c, true, "Телевизор", "Пульт: стрелки и «ОК»", cb);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(UI.dp(230), UI.WRAP);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(UI.dp(230), UI.WRAP);
        if (wide) { lp1.rightMargin = UI.dp(14); lp2.leftMargin = UI.dp(14); } else { lp1.bottomMargin = UI.dp(14); }
        cards.addView(phone, lp1);
        cards.addView(tv, lp2);
        col.addView(cards);
        defaultCard = tvDevice ? tv : phone;
        post(new Runnable() { @Override public void run() { if (defaultCard != null) defaultCard.requestFocus(); } });
    }

    private View card(Context c, boolean tv, String label, String hint, final Callback cb) {
        final int mode = tv ? 1 : 0;
        LinearLayout card = UI.col(c);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(UI.dp(20), UI.dp(22), UI.dp(20), UI.dp(22));
        UI.pressStroke(card, T.surface, T.outline, 20);
        card.addView(new Glyph(c, tv), new LinearLayout.LayoutParams(UI.dp(110), UI.dp(84)));
        TextView t = UI.tv(c, label, 19, T.text, 2);
        card.addView(t, UI.lp(UI.WRAP, UI.WRAP, 0, 14, 0, 0));
        TextView h = UI.tv(c, hint, 13.5f, T.text2, 0);
        h.setGravity(Gravity.CENTER);
        card.addView(h, UI.lp(UI.WRAP, UI.WRAP, 0, 4, 0, 0));
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { cb.picked(mode); }
        });
        Tv.makeFocusable(card);
        return card;
    }

    /** Рисунок устройства: телефон (вертикальный) или телевизор с подставкой. */
    private static final class Glyph extends View {
        private final boolean tv;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Glyph(Context c, boolean tv) { super(c); this.tv = tv; }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), s = Math.max(2f, UI.dp(3));
            p.setStyle(Paint.Style.FILL);
            p.setColor(T.surface2);
            p.setStrokeWidth(s);
            RectF r;
            if (tv) {
                r = new RectF(w * 0.08f, h * 0.06f, w * 0.92f, h * 0.74f);
                cv.drawRoundRect(r, UI.dp(8), UI.dp(8), p);
                p.setStyle(Paint.Style.STROKE); p.setColor(T.accent);
                cv.drawRoundRect(r, UI.dp(8), UI.dp(8), p);
                cv.drawLine(w * 0.5f, h * 0.74f, w * 0.5f, h * 0.88f, p);
                cv.drawLine(w * 0.3f, h * 0.9f, w * 0.7f, h * 0.9f, p);
            } else {
                float pw = h * 0.5f;
                r = new RectF((w - pw) / 2f, h * 0.02f, (w + pw) / 2f, h * 0.98f);
                cv.drawRoundRect(r, UI.dp(9), UI.dp(9), p);
                p.setStyle(Paint.Style.STROKE); p.setColor(T.accent);
                cv.drawRoundRect(r, UI.dp(9), UI.dp(9), p);
                cv.drawLine(w * 0.45f, h * 0.12f, w * 0.55f, h * 0.12f, p);
            }
        }
    }
}
