package app.vitrina;

import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import java.util.List;

/** Полноэкранный просмотр скриншотов со свайпом влево/вправо. */
public class ShotScreen extends Screen {
    @Override int maxWidthDp() { return Integer.MAX_VALUE / 8; }

    private final List<String> urls;
    private int idx;
    private ImageView iv;
    private TextView counter;
    private float downX;
    private boolean dragging;

    ShotScreen(List<String> urls, int idx) { this.urls = urls; this.idx = idx; }

    @Override View build(Context c) {
        FrameLayout root = new FrameLayout(c);
        root.setBackgroundColor(0xFF000000);
        iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        counter = UI.tv(c, "", 14, 0xFFFFFFFF, 1);
        counter.setBackground(UI.shape(0x66000000, 14));
        counter.setPadding(UI.dp(12), UI.dp(5), UI.dp(12), UI.dp(5));
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        cp.topMargin = UI.dp(16);
        root.addView(counter, cp);
        FrameLayout close = UI.iconBtn(c, Icons.CLOSE, 0xFFFFFFFF, new View.OnClickListener() {
            @Override public void onClick(View v) { host.pop(); }
        });
        FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(UI.dp(48), UI.dp(48), Gravity.TOP | Gravity.END);
        xp.topMargin = UI.dp(8);
        xp.rightMargin = UI.dp(8);
        root.addView(close, xp);

        root.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: downX = e.getX(); dragging = false; return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dx = e.getX() - downX;
                        if (Math.abs(dx) > UI.dp(8)) dragging = true;
                        if (dragging) {
                            // на краях списка двигаем с сопротивлением
                            boolean edge = (dx > 0 && idx == 0) || (dx < 0 && idx == urls.size() - 1);
                            iv.setTranslationX(edge ? dx / 3 : dx);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL: {
                        float dx = e.getX() - downX;
                        int w = v.getWidth();
                        if (dragging && dx < -w / 5f && idx < urls.size() - 1) go(1, w);
                        else if (dragging && dx > w / 5f && idx > 0) go(-1, w);
                        else iv.animate().translationX(0).setDuration(150).start();
                        return true;
                    }
                }
                return false;
            }
        });
        show();
        return root;
    }

    private void go(final int dir, final int w) {
        iv.animate().translationX(-dir * w).setDuration(140).withEndAction(new Runnable() {
            @Override public void run() {
                idx += dir;
                show();
                iv.setTranslationX(dir * w);
                iv.animate().translationX(0).setDuration(160).start();
            }
        }).start();
    }

    private void show() {
        counter.setText((idx + 1) + " / " + urls.size());
        Img.full(iv, urls.get(idx));
    }
}
