package app.vitrina;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

/** Ограничивает ширину содержимого (на планшетах оно остаётся по центру, по краям — фон). */
public class Centered extends FrameLayout {
    private final int maxPx;

    Centered(Context c, View child, int maxDp) {
        super(c);
        maxPx = maxDp >= Integer.MAX_VALUE / 16 ? Integer.MAX_VALUE : UI.dp(maxDp);
        addView(child, new LayoutParams(-1, -1));
    }

    @Override protected void onMeasure(int w, int h) {
        int size = MeasureSpec.getSize(w);
        if (MeasureSpec.getMode(w) != MeasureSpec.UNSPECIFIED && size > maxPx) {
            w = MeasureSpec.makeMeasureSpec(maxPx, MeasureSpec.EXACTLY);
        }
        super.onMeasure(w, h);
    }
}
