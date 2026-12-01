package app.vitrina;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class VersionsScreen extends Screen {
    private final long appId;
    private final String name;
    private int page;
    private boolean loading, more, alive = true;
    private LinearLayout list;
    private ScrollView sv;
    private StateView state;

    VersionsScreen(long appId, String name) { this.appId = appId; this.name = name; }

    @Override View build(Context c) {
        LinearLayout root = UI.col(c);
        root.addView(Comp.topBar(c, "Версии · " + name, new Runnable() { @Override public void run() { host.pop(); } }));
        FrameLayout body = new FrameLayout(c);
        sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        list = UI.col(c);
        list.setPadding(UI.dp(12), UI.dp(4), UI.dp(12), UI.dp(24));
        sv.addView(list);
        body.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        state = new StateView(c);
        body.addView(state, new FrameLayout.LayoutParams(-1, -1));
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        sv.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override public void onScrollChange(View v, int x, int y, int ox, int oy) {
                if (more && !loading && y + sv.getHeight() >= list.getHeight() - UI.dp(500)) loadPage();
            }
        });
        loadPage();
        return root;
    }

    private void loadPage() {
        if (loading) return;
        loading = true;
        final int p = page;
        if (p == 0) state.loading(); else SearchScreen.ProgressFooter.add(list, ctx);
        App.io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final Models.Page<Models.Version> r = Api.versions(appId, p);
                    App.main.post(new Runnable() {
                        @Override public void run() {
                            if (!alive) return;
                            loading = false;
                            SearchScreen.ProgressFooter.remove(list);
                            state.hide();
                            for (Models.Version v : r.items) list.addView(card(v), UI.lp(UI.MATCH, UI.WRAP, 0, 0, 0, 10));
                            more = r.hasMore();
                            page = p + 1;
                            if (p == 0 && r.items.isEmpty()) {
                                TextView t = UI.tv(ctx, "История версий недоступна", 15, T.text2, 0);
                                t.setGravity(Gravity.CENTER);
                                list.addView(t, UI.lp(UI.MATCH, UI.WRAP, 32, 60, 32, 0));
                            }
                        }
                    });
                } catch (final Throwable t) {
                    App.main.post(new Runnable() {
                        @Override public void run() {
                            if (!alive) return;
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

    private View card(Models.Version v) {
        LinearLayout card = UI.col(ctx);
        card.setBackground(UI.shape(T.surface, 16));
        card.setPadding(UI.dp(14), UI.dp(12), UI.dp(14), UI.dp(12));
        LinearLayout h = UI.row(ctx);
        h.addView(UI.tv(ctx, v.name.isEmpty() ? String.valueOf(v.code) : v.name, 16, T.text, 2), UI.weight(UI.WRAP, 1));
        h.addView(UI.tv(ctx, Util.date(v.date), 12.5f, T.text2, 0));
        card.addView(h);
        if (!v.whatsNew.trim().isEmpty()) {
            TextView t = UI.tv(ctx, v.whatsNew.trim(), 14, T.text2, 0);
            t.setLineSpacing(0, 1.15f);
            card.addView(t, UI.lp(UI.MATCH, UI.WRAP, 0, 8, 0, 0));
        }
        return card;
    }

    @Override void onDestroy() { alive = false; }
}
