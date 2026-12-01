package app.vitrina;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class ReviewsScreen extends Screen {
    private final String pkg, name;
    private final double rating;
    private final int votes;
    private int sortIdx = 0, page, reqId;
    private boolean loading, more, alive = true;
    private LinearLayout list, seg;
    private ScrollView sv;
    private StateView state;

    ReviewsScreen(String pkg, String name, double rating, int votes) { this.pkg = pkg; this.name = name; this.rating = rating; this.votes = votes; }

    @Override View build(final Context c) {
        LinearLayout root = UI.col(c);
        root.addView(Comp.topBar(c, "Отзывы", new Runnable() { @Override public void run() { host.pop(); } }));

        // шапка: приложение и общий рейтинг
        LinearLayout sum = UI.row(c);
        sum.setPadding(UI.dp(20), 0, UI.dp(20), UI.dp(12));
        TextView nm = UI.tv(c, name, 15, T.text2, 1);
        nm.setMaxLines(1);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sum.addView(nm, UI.weight(UI.WRAP, 1));
        if (rating > 0) {
            sum.addView(UI.icon(c, Icons.STAR, T.star, 15));
            sum.addView(UI.tv(c, " " + Util.rating(rating) + (votes > 0 ? "  ·  " + Util.count(votes) : ""), 14, T.text, 1));
        }
        root.addView(sum);

        // сортировка: четыре равных сегмента в одну строку, без прокрутки
        seg = UI.row(c);
        seg.setBackground(UI.shape(T.surface2, 14));
        seg.setPadding(UI.dp(4), UI.dp(4), UI.dp(4), UI.dp(4));
        root.addView(seg, UI.lp(UI.MATCH, 46, 16, 0, 16, 10));
        paintSeg();

        FrameLayout body = new FrameLayout(c);
        sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        list = UI.col(c);
        list.setPadding(UI.dp(16), UI.dp(4), UI.dp(16), UI.dp(24));
        sv.addView(list);
        body.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        state = new StateView(c);
        state.hide();
        body.addView(state, new FrameLayout.LayoutParams(-1, -1));
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        sv.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override public void onScrollChange(View v, int x, int y, int ox, int oy) {
                if (more && !loading && y + sv.getHeight() >= list.getHeight() - UI.dp(500)) loadPage();
            }
        });
        restart();
        return root;
    }

    private static final String[] SEG_LABELS = {"Новые", "Полезные", "Хорошие", "Плохие"};

    private void paintSeg() {
        seg.removeAllViews();
        for (int i = 0; i < SEG_LABELS.length; i++) {
            final int idx = i;
            boolean sel = i == sortIdx;
            TextView t = UI.tv(ctx, SEG_LABELS[i], 13.5f, sel ? T.onAccent : T.text2, sel ? 2 : 1);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            if (sel) UI.press(t, T.accent, 10); else UI.press(t, 0x00000000, 10);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { if (sortIdx != idx) { sortIdx = idx; paintSeg(); restart(); } }
            });
            seg.addView(t, new LinearLayout.LayoutParams(0, -1, 1f));
        }
    }

    private void restart() {
        reqId++;
        page = 0; more = false; loading = false;
        list.removeAllViews();
        sv.scrollTo(0, 0);
        loadPage();
    }

    private void loadPage() {
        if (loading) return;
        loading = true;
        final int id = reqId, p = page;
        if (p == 0) state.loading(); else SearchScreen.ProgressFooter.add(list, ctx);
        App.io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final Models.Page<Models.Comment> r = Api.comments(pkg, Api.SORTS[sortIdx][0], p, 20);
                    App.main.post(new Runnable() {
                        @Override public void run() {
                            if (!alive || id != reqId) return;
                            loading = false;
                            SearchScreen.ProgressFooter.remove(list);
                            state.hide();
                            for (Models.Comment m : r.items) list.addView(Comp.commentCard(ctx, m), UI.lp(UI.MATCH, UI.WRAP, 0, 0, 0, 10));
                            more = r.hasMore();
                            page = p + 1;
                            if (p == 0 && r.items.isEmpty()) {
                                TextView t = UI.tv(ctx, "Отзывов пока нет", 15, T.text2, 0);
                                t.setGravity(Gravity.CENTER);
                                list.addView(t, UI.lp(UI.MATCH, UI.WRAP, 32, 60, 32, 0));
                            }
                        }
                    });
                } catch (final Throwable t) {
                    App.main.post(new Runnable() {
                        @Override public void run() {
                            if (!alive || id != reqId) return;
                            loading = false;
                            SearchScreen.ProgressFooter.remove(list);
                            if (p == 0) state.error(Http.friendly(t), new Runnable() { @Override public void run() { loadPage(); } });
                            else { more = false; host.toast(Http.friendly(t)); }
                        }
                    });
                }
            }
        });
    }

    @Override void onDestroy() { alive = false; }
}
