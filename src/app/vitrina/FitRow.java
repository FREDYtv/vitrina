package app.vitrina;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;

/**
 * Горизонтальная полка приложений, подстраивающаяся под ширину экрана: карточки чуть растягиваются, чтобы справа
 * не оставалась пустая полоса (телефон, планшет, ТВ). Если приложений больше, чем помещается, виден край следующего.
 */
final class FitRow extends HorizontalScrollView {
    FitRow(Context c) { super(c); }

    /** Ширина карточки: w — доступная ширина, n — число карточек (колонок), base/max — обычная и предельная ширина. */
    static int cardWidth(int w, int n, int base, int max) {
        int cols = Math.max(1, w / base);
        if (n > cols) return (int) (w / (cols + 0.3f));
        return Math.max(base, Math.min(w / Math.max(1, n), max));
    }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        if (w > 0 && getChildCount() > 0) {
            ViewGroup row = (ViewGroup) getChildAt(0);
            int inner = w - getPaddingLeft() - getPaddingRight() - row.getPaddingLeft() - row.getPaddingRight();
            int n = row.getChildCount();
            if (inner > 0 && n > 0) {
                int cw = cardWidth(inner, n, UI.dp(96), UI.dp(140));
                for (int i = 0; i < n; i++) {
                    View col = row.getChildAt(i);
                    col.getLayoutParams().width = cw;
                    if ("col".equals(col.getTag())) {                 // режим «в две строки»: внутри колонки две карточки
                        ViewGroup g = (ViewGroup) col;
                        for (int k = 0; k < g.getChildCount(); k++) g.getChildAt(k).getLayoutParams().width = cw;
                    }
                }
            }
        }
        super.onMeasure(wSpec, hSpec);
    }
}
