package app.vitrina;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class SearchScreen extends Screen {
    private final String initial;
    private EditText et;
    private View clearBtn;
    private ScrollView sv;
    private LinearLayout list;
    private StateView state;
    private boolean resultsMode, programmatic, first = true, alive = true, loading, more;
    private final List<Models.Brief> loaded = new ArrayList<>();
    private boolean fRating, fNew, fInst, fSort;
    private int shown, autoPages;
    private LinearLayout filterBar;
    private int page, reqId;
    private String query = "";
    private Runnable debounce;

    private final boolean embedded;      // поиск как вкладка (главная выключена): без кнопок «назад» и «домой»

    SearchScreen(String q) { this(q, false); }
    SearchScreen(String q, boolean embedded) { initial = q == null ? "" : q; this.embedded = embedded; }

    @Override View build(final Context c) {
        LinearLayout root = UI.col(c);

        LinearLayout bar = UI.row(c);
        final boolean bottom = Prefs.searchBottom();
        bar.setPadding(UI.dp(embedded ? 12 : 4), UI.dp(4), UI.dp(12), UI.dp(bottom ? 8 : 4));
        View backBtn = UI.iconBtn(c, Icons.BACK, T.text, new View.OnClickListener() {
            @Override public void onClick(View v) { Util.hideKeyboard(v); host.pop(); }
        });
        if (!embedded) bar.addView(backBtn);
        LinearLayout field = UI.row(c);
        field.setBackground(UI.shape(T.surface2, 14));
        field.setPadding(UI.dp(14), 0, UI.dp(4), 0);
        field.addView(UI.icon(c, Icons.SEARCH, T.text2, 20));
        et = new EditText(c);
        et.setBackground(null);
        et.setHint("Поиск приложений");
        et.setHintTextColor(T.text2);
        et.setTextColor(T.text);
        et.setTextSize(16 * App.uiScale);
        et.setSingleLine(true);
        et.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        et.setPadding(UI.dp(10), 0, UI.dp(6), 0);
        field.addView(et, UI.weight(UI.MATCH, 1));
        clearBtn = UI.iconBtn(c, Icons.CLOSE, T.text2, new View.OnClickListener() {
            @Override public void onClick(View v) {
                setText("");
                resultsMode = false; filterBar.setVisibility(View.GONE);
                showIdle();
                Util.showKeyboard(et);
            }
        });
        clearBtn.setLayoutParams(new LinearLayout.LayoutParams(UI.dp(40), UI.dp(40)));
        clearBtn.setVisibility(View.GONE);
        field.addView(clearBtn);
        bar.addView(field, UI.lp(0, 48, 0, 0, 0, 0));
        ((LinearLayout.LayoutParams) field.getLayoutParams()).weight = 1;
        bar.addView(Comp.catalogChip(c, host, true), UI.lp(UI.WRAP, 34, 8, 0, 0, 0));
        if (!embedded) {
            View homeBtn = Comp.homeBtn(c, backBtn);
            if (homeBtn != null) bar.addView(homeBtn);
        }
        if (!bottom) root.addView(bar);

        // фильтры без прокрутки: на телефоне сетка 2×2, на широких экранах — одна строка
        filterBar = UI.col(c);
        filterBar.setPadding(UI.dp(16), UI.dp(2), UI.dp(16), UI.dp(6));
        filterBar.setVisibility(View.GONE);
        root.addView(filterBar, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout body = new FrameLayout(c);
        sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        sv.setFillViewport(true);
        list = UI.col(c);
        sv.addView(list, new FrameLayout.LayoutParams(-1, -2));
        body.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        state = new StateView(c);
        state.hide();
        body.addView(state, new FrameLayout.LayoutParams(-1, -1));
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        if (bottom) root.addView(bar);       // строка ввода внизу: достаёт большой палец, поднимается над клавиатурой

        sv.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override public void onScrollChange(View v, int x, int y, int ox, int oy) {
                if (resultsMode && more && !loading && y + sv.getHeight() >= list.getHeight() - UI.dp(500)) loadPage();
            }
        });
        et.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c2) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c2) { }
            @Override public void afterTextChanged(Editable e) {
                clearBtn.setVisibility(e.length() > 0 ? View.VISIBLE : View.GONE);
                if (programmatic) return;
                resultsMode = false; filterBar.setVisibility(View.GONE);
                reqId++;
                state.hide();
                if (e.toString().trim().isEmpty()) showIdle(); else scheduleSuggest(e.toString().trim());
            }
        });
        et.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int id, KeyEvent ev) {
                if (id == EditorInfo.IME_ACTION_SEARCH || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                    submit(et.getText().toString());
                    return true;
                }
                return false;
            }
        });
        return root;
    }

    private void setText(String s) {
        programmatic = true;
        et.setText(s);
        et.setSelection(s.length());
        programmatic = false;
        clearBtn.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE);
    }

    @Override void onShow() {
        if (!first) {
            // вкладка «Поиск»: при каждом заходе курсор сам встаёт в поле и открывается клавиатура
            if (embedded && !resultsMode && et.getText().length() == 0) {
                App.main.postDelayed(new Runnable() { @Override public void run() { if (alive) Util.showKeyboard(et); } }, 200);
            }
            return;
        }
        first = false;
        if (!initial.isEmpty()) { setText(initial); submit(initial); }
        else { showIdle(); App.main.postDelayed(new Runnable() { @Override public void run() { if (alive) Util.showKeyboard(et); } }, 200); }
    }

    // ---------- подсказки ----------

    private void showIdle() {
        list.removeAllViews();
        state.hide();
        List<String> h = Prefs.history();
        if (h.isEmpty()) {
            TextView t = UI.tv(ctx, "Введите название приложения или разработчика", 14.5f, T.text2, 0);
            t.setGravity(Gravity.CENTER);
            list.addView(t, UI.lp(UI.MATCH, UI.WRAP, 32, 60, 32, 0));
            return;
        }
        list.addView(Comp.sectionTitle(ctx, "Недавние запросы", "Очистить", new Runnable() {
            @Override public void run() { Prefs.clearHistory(); showIdle(); }
        }));
        for (String q : h) list.addView(suggestRow(Icons.HISTORY, q, true));
    }

    private void scheduleSuggest(final String text) {
        renderSuggest(text, null);
        if (debounce != null) App.main.removeCallbacks(debounce);
        final int id = ++reqId;
        debounce = new Runnable() {
            @Override public void run() {
                App.io.execute(new Runnable() {
                    @Override public void run() {
                        try {
                            final Models.Page<Models.Brief> p = Api.search(text, 0, 6);
                            App.main.post(new Runnable() {
                                @Override public void run() {
                                    if (alive && id == reqId && !resultsMode) renderSuggest(text, p.items);
                                }
                            });
                        } catch (Throwable ignored) { }
                    }
                });
            }
        };
        App.main.postDelayed(debounce, 250);
    }

    private void renderSuggest(String text, List<Models.Brief> apps) {
        list.removeAllViews();
        list.addView(suggestRow(Icons.SEARCH, text, false));
        String low = text.toLowerCase();
        int n = 0;
        for (String h : Prefs.history()) {
            if (h.toLowerCase().contains(low) && !h.equalsIgnoreCase(text) && n++ < 3) list.addView(suggestRow(Icons.HISTORY, h, true));
        }
        if (apps != null) {
            for (final Models.Brief b : apps) {
                LinearLayout r = UI.row(ctx);
                r.setPadding(UI.dp(16), UI.dp(8), UI.dp(16), UI.dp(8));
                UI.press(r, 0x00000000, 0);
                ImageView ic = UI.appIcon(ctx, 40, 10);
                Img.icon(ic, b.icon);
                r.addView(ic);
                LinearLayout t = UI.col(ctx);
                t.addView(UI.line(ctx, b.name, 15.5f, T.text, 1));
                if (!b.desc.isEmpty()) t.addView(UI.line(ctx, b.desc, 12.5f, T.text2, 0));
                r.addView(t, UI.lp(0, UI.WRAP, 14, 0, 0, 0));
                ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
                r.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Util.hideKeyboard(v);
                        Prefs.addHistory(b.name);
                        host.openApp(b, b.pkg);
                    }
                });
                list.addView(r);
            }
        }
    }

    private View suggestRow(int iconType, final String text, final boolean history) {
        LinearLayout r = UI.row(ctx);
        r.setPadding(UI.dp(16), 0, UI.dp(4), 0);
        UI.press(r, 0x00000000, 0);
        r.addView(UI.icon(ctx, iconType, T.text2, 20));
        r.addView(UI.line(ctx, text, 16, T.text, 0), UI.lp(0, UI.WRAP, 16, 0, 8, 0));
        ((LinearLayout.LayoutParams) r.getChildAt(1).getLayoutParams()).weight = 1;
        if (history) {
            r.addView(UI.iconBtn(ctx, Icons.CLOSE, T.text2, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Prefs.removeHistory(text);
                    if (et.getText().toString().trim().isEmpty()) showIdle(); else renderSuggest(et.getText().toString().trim(), null);
                }
            }));
        }
        r.addView(UI.iconBtn(ctx, Icons.ARROW_UL, T.text2, new View.OnClickListener() {
            @Override public void onClick(View v) {
                setText(text);
                scheduleSuggest(text);
                Util.showKeyboard(et);
            }
        }));
        r.setLayoutParams(new LinearLayout.LayoutParams(-1, UI.dp(52)));
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setText(text); submit(text); }
        });
        return r;
    }

    // ---------- результаты ----------

    /** Каталог сменили, пока открыт поиск: остаёмся на экране и заново показываем результаты по тому же запросу. */
    @Override void onCatalogChanged() {
        if (resultsMode && query != null && !query.isEmpty()) submit(query);
    }

    private void submit(String raw) {
        final String q = raw.trim();
        if (q.isEmpty()) return;
        Util.hideKeyboard(et);
        et.clearFocus();
        Prefs.addHistory(q);
        query = q;
        resultsMode = true;
        loaded.clear();
        shown = 0;
        autoPages = 0;
        filterBar.setVisibility(View.VISIBLE);
        paintFilters();
        page = 0;
        more = false;
        reqId++;
        list.removeAllViews();
        sv.scrollTo(0, 0);
        loadPage();
    }

    private void loadPage() {
        if (loading) return;
        loading = true;
        final int id = reqId;
        final int p = page;
        final String q = query;
        if (p == 0) state.loading();
        else {
            ProgressFooter.add(list, ctx);
        }
        App.io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final Models.Page<Models.Brief> r = Api.search(q, p, 20);
                    if (Prefs.catalogTv()) TvCatalog.resolve(r.items);       // каталог ТВ: узнаём у RuStore, что подходит телевизору
                    App.main.post(new Runnable() {
                        @Override public void run() {
                            if (!alive || id != reqId) return;
                            loading = false;
                            ProgressFooter.remove(list);
                            state.hide();
                            loaded.addAll(r.items);
                            more = r.hasMore();
                            page = p + 1;
                            if (fSort) rebuild();
                            else for (Models.Brief b : r.items) if (passes(b)) { list.addView(rowFor(b)); shown++; }
                            if (!fSort) checkAutoLoad();
                            if (p == 0 && r.items.isEmpty()) {
                                TextView t = UI.tv(ctx, "Ничего не найдено по запросу «" + q + "»", 15, T.text2, 0);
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
                            ProgressFooter.remove(list);
                            if (p == 0) {
                                state.error(Http.friendly(t), new Runnable() {
                                    @Override public void run() { loadPage(); }
                                });
                            } else {
                                more = false;
                                host.toast(Http.friendly(t));
                            }
                        }
                    });
                }
            }
        });
    }

    // ---------- фильтры результатов ----------

    private boolean passes(Models.Brief b) {
        if (TvCatalog.hidden(b)) return false;             // каталог ТВ: только то, что RuStore помечает как подходящее для ТВ
        if (fRating && b.rating < 4.0) return false;
        if (fNew || fInst) {
            boolean inst = Util.installedVersion(ctx, b.pkg) >= 0;
            if (fNew && inst) return false;
            if (fInst && !inst) return false;
        }
        return true;
    }

    private View rowFor(final Models.Brief b) {
        return Comp.appRow(ctx, b, new Runnable() { @Override public void run() { host.openApp(b, b.pkg); } });
    }

    private void paintFilters() {
        filterBar.removeAllViews();
        int perRow = ctx.getResources().getConfiguration().screenWidthDp >= 600 ? 4 : 2;
        LinearLayout[] rows = new LinearLayout[4 / perRow];
        for (int i = 0; i < rows.length; i++) {
            rows[i] = UI.row(ctx);
            filterBar.addView(rows[i], UI.lp(UI.MATCH, 40, 0, 0, 0, i == rows.length - 1 ? 0 : 8));
        }
        addFilter(rows[0], "Рейтинг 4+", fRating, new Runnable() { @Override public void run() { fRating = !fRating; } });
        addFilter(rows[0], "Не установлены", fNew, new Runnable() { @Override public void run() { fNew = !fNew; if (fNew) fInst = false; } });
        addFilter(rows[rows.length > 1 ? 1 : 0], "Установлены", fInst, new Runnable() { @Override public void run() { fInst = !fInst; if (fInst) fNew = false; } });
        addFilter(rows[rows.length > 1 ? 1 : 0], "По рейтингу", fSort, new Runnable() { @Override public void run() { fSort = !fSort; } });
    }

    /** Кнопка фильтра: ячейки в строке равной ширины, текст в одну строку. */
    private void addFilter(LinearLayout row, String label, boolean on, final Runnable toggle) {
        TextView chip = UI.chip(ctx, label, on, new View.OnClickListener() {
            @Override public void onClick(View v) {
                toggle.run();
                paintFilters();
                autoPages = 0;
                rebuild();
            }
        });
        chip.setSingleLine(true);
        chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
        chip.setPadding(UI.dp(8), 0, UI.dp(8), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
        if (row.getChildCount() > 0) lp.leftMargin = UI.dp(8);
        row.addView(chip, lp);
    }

    @Override void onResize() { if (filterBar.getVisibility() == View.VISIBLE) paintFilters(); }

    private void rebuild() {
        list.removeAllViews();
        shown = 0;
        List<Models.Brief> v = new ArrayList<>(loaded);
        if (fSort) {
            Collections.sort(v, new Comparator<Models.Brief>() {
                @Override public int compare(Models.Brief a, Models.Brief b) { return Double.compare(b.rating, a.rating); }
            });
        }
        for (Models.Brief b : v) if (passes(b)) { list.addView(rowFor(b)); shown++; }
        if (shown == 0 && !loaded.isEmpty() && !more) {
            TextView t = UI.tv(ctx, "Ничего не подошло под выбранные фильтры", 15, T.text2, 0);
            t.setGravity(Gravity.CENTER);
            list.addView(t, UI.lp(UI.MATCH, UI.WRAP, 32, 60, 32, 0));
        }
        checkAutoLoad();
    }

    /** Если фильтры скрыли почти всё, а результаты ещё есть — подгружаем следующие страницы сами. */
    private void checkAutoLoad() {
        if (resultsMode && more && !loading && shown < 8 && autoPages < 6) { autoPages++; loadPage(); }
    }

    @Override void onDestroy() { alive = false; if (debounce != null) App.main.removeCallbacks(debounce); }

    /** Индикатор «подгружаем ещё» в конце списка. */
    static class ProgressFooter {
        static final String TAG = "footer";
        static void add(LinearLayout l, Context c) {
            android.widget.ProgressBar pb = new android.widget.ProgressBar(c);
            pb.setTag(TAG);
            pb.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(T.accent));
            l.addView(pb, UI.lp(32, 32, 0, 16, 0, 16));
            ((LinearLayout.LayoutParams) pb.getLayoutParams()).gravity = Gravity.CENTER_HORIZONTAL;
        }
        static void remove(LinearLayout l) {
            for (int i = l.getChildCount() - 1; i >= 0; i--) if (TAG.equals(l.getChildAt(i).getTag())) l.removeViewAt(i);
        }
    }
}
