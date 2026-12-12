package app.vitrina;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.ViewGroup;
import android.widget.ImageView;

/**
 * Плитка скриншота: высота задана, а ширина берётся из пропорций самой картинки, поэтому горизонтальные скриншоты
 * (а на ТВ почти все такие) не обрезаются. Пока картинка не загружена, плитка вертикальная, как раньше.
 */
final class ShotImage extends ImageView {
    ShotImage(Context c) { super(c); }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        Drawable d = getDrawable();
        ViewGroup.LayoutParams lp = getLayoutParams();
        if (d == null || d.getIntrinsicWidth() <= 0 || d.getIntrinsicHeight() <= 0 || lp == null || lp.height <= 0) {
            super.onMeasure(wSpec, hSpec);
            return;
        }
        float aspect = (float) d.getIntrinsicWidth() / d.getIntrinsicHeight();
        aspect = Math.max(0.4f, Math.min(2.2f, aspect));
        int h = lp.height;
        int w = Math.round(h * aspect);
        int max = Math.round(getResources().getDisplayMetrics().widthPixels * (Prefs.isTv() ? 0.55f : 0.85f));
        if (w > max) { w = max; h = Math.round(w / aspect); }
        setMeasuredDimension(w, h);
    }
}
