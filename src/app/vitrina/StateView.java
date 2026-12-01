package app.vitrina;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** Индикатор загрузки или сообщение об ошибке с кнопкой «Повторить». */
public class StateView extends FrameLayout {
    private final ProgressBar pb;
    private final LinearLayout err;
    private final TextView msg;
    private final TextView retry;

    StateView(Context c) {
        super(c);
        pb = new ProgressBar(c);
        pb.setIndeterminateTintList(ColorStateList.valueOf(T.accent));
        addView(pb, new LayoutParams(UI.dp(36), UI.dp(36), Gravity.CENTER));
        err = UI.col(c);
        err.setGravity(Gravity.CENTER_HORIZONTAL);
        msg = UI.tv(c, "", 15, T.text2, 0);
        msg.setGravity(Gravity.CENTER);
        err.addView(msg, UI.lp(UI.MATCH, UI.WRAP, 24, 0, 24, 16));
        retry = UI.button(c, "Повторить", false, null);
        err.addView(retry, UI.lp(UI.WRAP, UI.WRAP));
        addView(err, new LayoutParams(UI.MATCH, UI.WRAP, Gravity.CENTER));
        loading();
    }

    void loading() { setVisibility(VISIBLE); pb.setVisibility(VISIBLE); err.setVisibility(GONE); }

    void error(String m, final Runnable onRetry) {
        setVisibility(VISIBLE);
        pb.setVisibility(GONE);
        err.setVisibility(VISIBLE);
        msg.setText(m);
        retry.setVisibility(onRetry == null ? GONE : VISIBLE);
        retry.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { loading(); if (onRetry != null) onRetry.run(); }
        });
    }

    void hide() { setVisibility(GONE); }
}
