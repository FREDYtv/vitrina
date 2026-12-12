package app.vitrina;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

/**
 * Полноэкранный просмотр скриншотов. Три страницы (предыдущая, текущая, следующая) лежат в ленте и идут за пальцем,
 * поэтому соседний снимок виден сразу при перетаскивании. Переход срабатывает по расстоянию или по скорости жеста,
 * внизу — точки, которые плавно перетекают вслед за лентой.
 */
public class ShotScreen extends Screen {
    @Override int maxWidthDp() { return Integer.MAX_VALUE / 8; }

    /** Если снимков больше, вместо точек показываем счётчик «3 / 20». */
    private static final int MAX_DOTS = 12;

    private final List<String> urls;
    private int idx;
    private final ImageView[] pg = new ImageView[3];   // 0 — предыдущая, 1 — текущая, 2 — следующая
    private FrameLayout root;
    private View[] dots;
    private TextView counter;
    private float offset;                              // сдвиг ленты в пикселях: > 0 — тянем к предыдущему снимку
    private float downX, downY;
    private boolean dragging;
    private VelocityTracker vt;
    private ValueAnimator anim;

    ShotScreen(List<String> urls, int idx) {
        this.urls = urls;
        this.idx = Math.max(0, Math.min(idx, urls.size() - 1));
    }

    @Override View build(Context c) {
        root = new FrameLayout(c);
        root.setBackgroundColor(0xFF000000);
        for (int i = 0; i < 3; i++) {
            pg[i] = new ImageView(c);
            pg[i].setScaleType(ImageView.ScaleType.FIT_CENTER);
            root.addView(pg[i], new FrameLayout.LayoutParams(-1, -1));
        }
        loadAt(pg[1], idx);
        loadAt(pg[0], idx - 1);
        loadAt(pg[2], idx + 1);

        int n = urls.size();
        if (n > 1 && n <= MAX_DOTS) {
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            dots = new View[n];
            for (int i = 0; i < n; i++) {
                View d = new View(c);
                d.setBackground(UI.shape(0xFFFFFFFF, 4));
                row.addView(d, UI.lp(7, 7, 3, 0, 3, 0));
                dots[i] = d;
            }
            FrameLayout.LayoutParams dp = new FrameLayout.LayoutParams(-2, UI.dp(16), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            dp.bottomMargin = UI.dp(28);
            root.addView(row, dp);
        } else if (n > MAX_DOTS) {
            counter = UI.tv(c, "", 14, 0xFFFFFFFF, 1);
            counter.setBackground(UI.shape(0x66000000, 14));
            counter.setPadding(UI.dp(12), UI.dp(5), UI.dp(12), UI.dp(5));
            FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            cp.bottomMargin = UI.dp(24);
            root.addView(counter, cp);
        }

        FrameLayout close = UI.iconBtn(c, Icons.CLOSE, 0xFFFFFFFF, new View.OnClickListener() {
            @Override public void onClick(View v) { host.pop(); }
        });
        FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(UI.dp(48), UI.dp(48), Gravity.TOP | Gravity.END);
        xp.topMargin = UI.dp(8);
        xp.rightMargin = UI.dp(8);
        root.addView(close, xp);

        // ширина известна только после разметки (и меняется при повороте): тогда и расставляем страницы
        root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (r - l != or - ol) applyOffset();
            }
        });
        final float slop = UI.dp(4);                   // порог начала жеста меньше системного: отклик ощущается быстрее
        final float fling = ViewConfiguration.get(c).getScaledMinimumFlingVelocity() * 3f;
        final float maxFling = ViewConfiguration.get(c).getScaledMaximumFlingVelocity();
        root.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        if (anim != null && anim.isRunning()) anim.end();   // дозавершаем прошлый переход, лента сразу «ловится» пальцем
                        downX = e.getX();
                        downY = e.getY();
                        dragging = false;
                        if (vt != null) vt.recycle();
                        vt = VelocityTracker.obtain();
                        vt.addMovement(e);
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        if (vt == null) return true;
                        vt.addMovement(e);
                        float dx = e.getX() - downX;
                        if (!dragging && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(e.getY() - downY)) dragging = true;
                        if (dragging) {
                            boolean edge = (dx > 0 && idx == 0) || (dx < 0 && idx == urls.size() - 1);
                            offset = edge ? dx / 3f : dx;           // на краях списка — с сопротивлением
                            applyOffset();
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL: {
                        if (vt == null) return true;
                        vt.addMovement(e);
                        vt.computeCurrentVelocity(1000, maxFling);
                        float vx = vt.getXVelocity();
                        vt.recycle();
                        vt = null;
                        int w = root.getWidth();
                        int dir = 0;                               // +1 — следующий снимок, -1 — предыдущий
                        if (dragging && e.getActionMasked() == MotionEvent.ACTION_UP) {
                            if (Math.abs(vx) > fling) dir = vx < 0 ? 1 : -1;
                            else if (Math.abs(offset) > w * 0.15f) dir = offset < 0 ? 1 : -1;
                        }
                        if (dir == 1 && idx >= urls.size() - 1) dir = 0;
                        if (dir == -1 && idx <= 0) dir = 0;
                        settle(dir, Math.abs(vx));
                        return true;
                    }
                }
                return false;
            }
        });
        updateCounter();
        applyOffset();
        return root;
    }

    /** Пульт: стрелки влево и вправо листают скриншоты. */
    @Override boolean onKey(int k) {
        if (k != android.view.KeyEvent.KEYCODE_DPAD_LEFT && k != android.view.KeyEvent.KEYCODE_DPAD_RIGHT) return false;
        if (anim != null && anim.isRunning()) return true;
        if (k == android.view.KeyEvent.KEYCODE_DPAD_LEFT && idx > 0) settle(-1, 0);
        else if (k == android.view.KeyEvent.KEYCODE_DPAD_RIGHT && idx < urls.size() - 1) settle(1, 0);
        return true;
    }

    /** Доводит ленту до ближайшего положения: dir = 0 — возврат на место, ±1 — переход к соседнему снимку. */
    private void settle(final int dir, float speed) {
        final float w = Math.max(1, root.getWidth());
        float target = dir == 1 ? -w : dir == -1 ? w : 0;
        float dist = Math.abs(target - offset);
        if (dist < 1) { finish(dir); return; }
        // быстрый жест — короткая анимация, медленный — подольше, но не дольше 260 мс
        int dur = (int) Math.max(110, Math.min(260, dist * 1000f / Math.max(speed, w * 2.2f)));
        anim = ValueAnimator.ofFloat(offset, target);
        anim.setDuration(dur);
        anim.setInterpolator(new DecelerateInterpolator(1.6f));
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                offset = (Float) a.getAnimatedValue();
                applyOffset();
            }
        });
        anim.addListener(new AnimatorListenerAdapter() {
            private boolean done;
            @Override public void onAnimationEnd(Animator a) {
                if (done) return;
                done = true;
                finish(dir);
            }
        });
        anim.start();
    }

    private void finish(int dir) {
        if (dir == 1) {
            ImageView t = pg[0]; pg[0] = pg[1]; pg[1] = pg[2]; pg[2] = t;
            idx++;
            loadAt(pg[2], idx + 1);
        } else if (dir == -1) {
            ImageView t = pg[2]; pg[2] = pg[1]; pg[1] = pg[0]; pg[0] = t;
            idx--;
            loadAt(pg[0], idx - 1);
        }
        offset = 0;
        applyOffset();
        updateCounter();
    }

    private void loadAt(ImageView v, int i) {
        if (i >= 0 && i < urls.size()) {
            Img.full(v, urls.get(i));
        } else {
            v.setTag(null);
            v.setImageDrawable(null);
        }
    }

    private void applyOffset() {
        float w = root.getWidth();
        pg[0].setTranslationX(offset - w);
        pg[1].setTranslationX(offset);
        pg[2].setTranslationX(offset + w);
        pg[0].setVisibility(offset > 0 ? View.VISIBLE : View.INVISIBLE);   // соседей рисуем только когда они видны
        pg[2].setVisibility(offset < 0 ? View.VISIBLE : View.INVISIBLE);
        if (dots != null && w > 0) {
            float pos = idx - offset / w;                                    // дробная позиция «окна» между снимками
            for (int i = 0; i < dots.length; i++) {
                float t = Math.max(0f, 1f - Math.abs(i - pos));
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) dots[i].getLayoutParams();
                int width = UI.dp(7 + 11 * t);
                if (lp.width != width) { lp.width = width; dots[i].setLayoutParams(lp); }
                dots[i].setAlpha(0.4f + 0.6f * t);
            }
        }
    }

    private void updateCounter() {
        if (counter != null) counter.setText((idx + 1) + " / " + urls.size());
    }

    @Override void onResize() { applyOffset(); }

    @Override void onDestroy() {
        if (anim != null) anim.cancel();
        if (vt != null) { vt.recycle(); vt = null; }
    }
}
