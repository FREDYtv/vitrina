package app.vitrina;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

public class HomeScreen extends Screen {
    /** Все доступные полки; какие из них показывать, выбирается в настройках. */
    static final String[][] SHELVES = {
            {"Мессенджеры", "мессенджер"}, {"Соцсети", "социальная сеть"}, {"Банки и финансы", "банк"},
            {"Видео и ТВ", "видео"}, {"Игры", "игра"}, {"Музыка", "музыка"}, {"Браузеры", "браузер"},
            {"Карты и навигация", "карты"}, {"Нейросети и ИИ", "нейросеть"}, {"Покупки и доставка", "доставка"},
            {"Такси и транспорт", "такси"}, {"Образование", "обучение"}, {"Здоровье и фитнес", "фитнес"},
            {"Фото и редакторы", "фоторедактор"}, {"Книги и чтение", "книги"}, {"Госуслуги и документы", "госуслуги"},
            {"Погода", "погода"}, {"Офис и работа", "офис"}, {"Файлы и утилиты", "файловый менеджер"}};
    /** По умолчанию: прежние семь полок плюс нейросети, покупки, образование и госуслуги. */
    static final int DEFAULT_MASK = (1 << 0) | (1 << 2) | (1 << 3) | (1 << 4) | (1 << 5) | (1 << 6) | (1 << 7)
            | (1 << 8) | (1 << 9) | (1 << 11) | (1 << 15);
    /** Подборки для ТВ: поиск по каталогу RuStore (отдельного ТВ-фильтра в API нет), запросы подобраны под телевизор. */
    static final String[][] TV_SHELVES = {
            {"Приложения для Android TV", "android tv"}, {"Онлайн-кинотеатры", "кинотеатр тв"}, {"ТВ и IPTV", "iptv"},
            {"Видеоплееры", "видеоплеер тв"}, {"Музыка", "музыка тв"}, {"Игры для ТВ", "игры тв"},
            {"Браузеры", "браузер тв"}, {"Лаунчеры и оболочки", "лаунчер тв"}, {"Утилиты для ТВ", "файловый менеджер тв"}};
    static final String[][] TV_CATS = {
            {"Android TV", "android tv"}, {"Кино", "кинотеатр"}, {"IPTV", "iptv"}, {"Плееры", "плеер"},
            {"Спорт", "спорт тв"}, {"Детям", "мультики дети"}, {"Игры", "игры тв"}, {"Музыка", "музыка"}};

    private static final String[][] CATS = {
            {"Мессенджеры", "мессенджер"}, {"Соцсети", "социальная сеть"}, {"Банки", "банк"}, {"Игры", "игры"},
            {"Видео", "видео"}, {"Музыка", "музыка"}, {"Карты", "карты"}, {"Браузеры", "браузер"},
            {"Покупки", "магазин"}, {"Образование", "обучение"}, {"Здоровье", "здоровье"}, {"Такси", "такси"},
            {"Нейросети", "нейросеть"}, {"Госуслуги", "госуслуги"}, {"Фото", "фоторедактор"}, {"Книги", "книги"}};

    @Override int maxWidthDp() { return Prefs.isTv() ? 1600 : 1000; }

    private LinearLayout histBox, favBox, recentBox;
    private boolean alive = true;

    @Override View build(final Context c) {
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = UI.col(c);
        col.setPadding(0, UI.dp(8), 0, UI.dp(24));
        sv.addView(col);

        LinearLayout head = UI.row(c);
        TextView title = UI.tv(c, "Витрина", 30, T.text, 2);
        head.addView(title, UI.weight(UI.WRAP, 1));
        head.addView(Comp.catalogChip(c, host, false), UI.lp(UI.WRAP, 34, 8, 0, 0, 0));
        col.addView(head, UI.lp(UI.MATCH, UI.WRAP, 20, 12, 20, 0));
        col.addView(UI.tv(c, Prefs.catalogTv() ? "Подборки для ТВ · без рекламы и трекеров" : "Каталог RuStore · без рекламы и трекеров", 13.5f, T.text2, 0), UI.lp(UI.WRAP, UI.WRAP, 20, 2, 20, 14));

        LinearLayout pill = UI.row(c);
        pill.setPadding(UI.dp(16), 0, UI.dp(16), 0);
        UI.pressStroke(pill, T.surface, T.outline, 14);
        Tv.prefer(pill);                      // пульт: на главной фокус сразу на строке поиска
        pill.addView(UI.icon(c, Icons.SEARCH, T.text2, 22));
        pill.addView(UI.tv(c, "Поиск приложений", 16, T.text2, 0), UI.lp(UI.WRAP, UI.WRAP, 12, 0, 0, 0));
        pill.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { host.openSearch(""); }
        });
        final boolean pillBottom = Prefs.searchBottom();
        if (!pillBottom) col.addView(pill, UI.lp(UI.MATCH, 52, 16, 0, 16, 0));

        histBox = UI.col(c);
        col.addView(histBox);
        favBox = UI.col(c);
        col.addView(favBox);
        recentBox = UI.col(c);
        col.addView(recentBox);

        if (Prefs.homeFull()) {
        col.addView(Comp.sectionTitle(c, "Категории", null, null));
        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = UI.row(c);
        chips.setPadding(UI.dp(16), 0, UI.dp(16), 0);
        for (final String[] cat : (Prefs.catalogTv() ? TV_CATS : CATS)) {
            chips.addView(UI.chip(c, cat[0], false, new View.OnClickListener() {
                @Override public void onClick(View v) { host.openSearch(cat[1]); }
            }), UI.lp(UI.WRAP, 38, 0, 0, 8, 0));
        }
        hs.addView(chips);
        col.addView(hs);

        java.util.List<String[]> shown = new java.util.ArrayList<>();
        if (Prefs.catalogTv()) {
            for (String[] s : TV_SHELVES) shown.add(s);
        } else {
            int mask = Prefs.shelfMask();
            for (int si = 0; si < SHELVES.length; si++) if ((mask & (1 << si)) != 0) shown.add(SHELVES[si]);
        }
        for (final String[] sh : shown) {
            final View shelfTitle = Comp.sectionTitle(c, sh[0], "Все", new Runnable() {
                @Override public void run() { host.openSearch(sh[1]); }
            });
            col.addView(shelfTitle);
            final FrameLayout slot = new FrameLayout(c);
            final StateView st = new StateView(c);
            slot.addView(st, new FrameLayout.LayoutParams(-1, UI.dp(130)));
            col.addView(slot);
            load(c, sh[1], slot, st, shelfTitle);
        }
        }
        if (!pillBottom) return sv;
        // «Поле поиска внизу»: строка поиска закреплена у нижнего края, прокручивается только содержимое
        LinearLayout root = UI.col(c);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(pill, UI.lp(UI.MATCH, 52, 16, 6, 16, 10));
        return root;
    }

    private void load(final Context c, final String query, final FrameLayout slot, final StateView st, final View title) {
        st.loading();
        App.io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final boolean tvCat = Prefs.catalogTv();
                    final Models.Page<Models.Brief> p = Api.search(query, 0, tvCat ? 16 : 12);
                    if (tvCat) TvCatalog.resolve(p.items);            // каталог ТВ: узнаём у RuStore, что подходит телевизору
                    final java.util.List<Models.Brief> shown = tvCat ? TvCatalog.filter(p.items) : p.items;
                    App.main.post(new Runnable() {
                        @Override public void run() {
                            if (!alive) return;
                            slot.removeAllViews();
                            if (shown.isEmpty()) { slot.setVisibility(View.GONE); title.setVisibility(View.GONE); return; }
                            slot.addView(Comp.shelfRow(c, shown, host));
                        }
                    });
                } catch (final Throwable t) {
                    App.main.post(new Runnable() {
                        @Override public void run() {
                            if (!alive) return;
                            st.error(Http.friendly(t), new Runnable() {
                                @Override public void run() { load(c, query, slot, st, title); }
                            });
                        }
                    });
                }
            }
        });
    }

    private void renderHistory() {
        histBox.removeAllViews();
        List<String> h = Prefs.history();
        if (h.isEmpty()) return;
        histBox.addView(Comp.sectionTitle(ctx, "Недавние запросы", "Очистить", new Runnable() {
            @Override public void run() { Prefs.clearHistory(); renderHistory(); }
        }));
        HorizontalScrollView hs = new HorizontalScrollView(ctx);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = UI.row(ctx);
        chips.setPadding(UI.dp(16), 0, UI.dp(16), 0);
        for (int i = 0; i < Math.min(10, h.size()); i++) {
            final String q = h.get(i);
            chips.addView(UI.chip(ctx, q, false, new View.OnClickListener() {
                @Override public void onClick(View v) { host.openSearch(q); }
            }), UI.lp(UI.WRAP, 38, 0, 0, 8, 0));
        }
        hs.addView(chips);
        histBox.addView(hs);
    }

    private void renderFavs() {
        favBox.removeAllViews();
        if (!Prefs.showFavs()) return;
        List<Models.Brief> l = Favs.list();
        if (l.isEmpty()) return;
        favBox.addView(Comp.sectionTitle(ctx, "Избранное", null, null));
        favBox.addView(Comp.shelfRow(ctx, l, host));
    }

    private void renderRecent() {
        recentBox.removeAllViews();
        if (!Prefs.showRecent()) return;
        List<Models.Brief> l = Recent.list();
        if (l.isEmpty()) return;
        recentBox.addView(Comp.sectionTitle(ctx, "Недавно смотрели", "Очистить", new Runnable() {
            @Override public void run() { Recent.clear(); renderRecent(); }
        }));
        recentBox.addView(Comp.shelfRow(ctx, l, host));
    }

    @Override void onShow() { renderHistory(); renderFavs(); renderRecent(); }
    @Override void onDestroy() { alive = false; }
}
