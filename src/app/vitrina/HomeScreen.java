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
    /** По умолчанию: прежние семь полок плюс нейросети, покупки, образование и госуслуги (значение задано в Prefs.DEFAULT_SHELVES_MASK). */
    static final int DEFAULT_MASK = Prefs.DEFAULT_SHELVES_MASK;
    /** Подборки для ТВ: поиск по каталогу RuStore (отдельного ТВ-фильтра в API нет), запросы подобраны под телевизор. */
    static final String[][] TV_SHELVES = {
            {"Онлайн-кинотеатры", "кино"}, {"ТВ и IPTV", "iptv"}, {"Видеоплееры", "плеер"}, {"Музыка", "музыка"},
            {"Игры", "игра"}, {"Браузеры", "браузер"}, {"Лаунчеры и оболочки", "лаунчер"}, {"Детям", "мультики"},
            {"Спорт", "спорт"}, {"Утилиты", "файловый менеджер"}};
    static final String[][] TV_CATS = {
            {"Кино", "кинотеатр"}, {"IPTV", "iptv"}, {"Плееры", "плеер"}, {"Спорт", "спорт"},
            {"Детям", "мультики"}, {"Игры", "игры"}, {"Музыка", "музыка"}};

    /** Дополнительные темы для «Подборки дня»: каждый день и по кнопке обновления выбираются другие. */
    private static final String[][] EXTRA = {
            {"Путешествия", "путешествия"}, {"Автомобилистам", "авто"}, {"Кулинария", "рецепты"}, {"Спорт и активность", "спорт"},
            {"Инвестиции", "инвестиции"}, {"Знакомства", "знакомства"}, {"Клавиатуры", "клавиатура"}, {"Будильники и напоминания", "будильник"},
            {"Изучение языков", "английский"}, {"Для детей", "детям"}, {"Радио и подкасты", "радио"}, {"Заметки и списки", "заметки"}};

    private static final String[][] CATS = {
            {"Мессенджеры", "мессенджер"}, {"Соцсети", "социальная сеть"}, {"Банки", "банк"}, {"Игры", "игры"},
            {"Видео", "видео"}, {"Музыка", "музыка"}, {"Карты", "карты"}, {"Браузеры", "браузер"},
            {"Покупки", "магазин"}, {"Образование", "обучение"}, {"Здоровье", "здоровье"}, {"Такси", "такси"},
            {"Нейросети", "нейросеть"}, {"Госуслуги", "госуслуги"}, {"Фото", "фоторедактор"}, {"Книги", "книги"}};

    @Override int maxWidthDp() { return Prefs.isTv() ? 1600 : 1000; }

    private LinearLayout bannerBox, histBox, favBox, recentBox;
    private UpdateFlow bannerFlow;
    private boolean alive = true;

    @Override View build(final Context c) {
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = UI.col(c);
        col.setPadding(0, UI.dp(8), 0, UI.dp(24));
        sv.addView(col);

        LinearLayout head = UI.row(c);
        TextView title = UI.tv(c, "Витрина", 30, T.text, 2);
        title.setSingleLine(true);
        head.addView(title, UI.weight(UI.WRAP, 1));
        head.addView(UI.iconBtn(c, Icons.UPDATE, T.text, new View.OnClickListener() {       // другие подборки
            @Override public void onClick(View v) { Prefs.bumpHome(); host.catalogChanged(); }
        }));
        col.addView(head, UI.lp(UI.MATCH, UI.WRAP, 20, 12, 20, 0));
        col.addView(UI.tv(c, Prefs.catalogTv() ? "Подборки для ТВ · без рекламы и трекеров" : "Каталог RuStore · без рекламы и трекеров", 13.5f, T.text2, 0), UI.lp(UI.WRAP, UI.WRAP, 20, 2, 20, 8));
        col.addView(Comp.catalogChip(c, host, false), UI.lp(UI.WRAP, 38, 20, 0, 20, 12));

        bannerBox = UI.col(c);
        col.addView(bannerBox);
        refreshBanner(c);
        checkBanner(c);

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
            if (Prefs.homeDaily()) {                                  // три темы дня сверху после первой полки
                java.util.List<String[]> pool = new java.util.ArrayList<>(java.util.Arrays.asList(EXTRA));
                for (int si = 0; si < SHELVES.length; si++) if ((mask & (1 << si)) == 0) pool.add(SHELVES[si]);
                java.util.Collections.shuffle(pool, new java.util.Random(Prefs.homeSeed()));
                for (int k = 0; k < 3 && k < pool.size(); k++) {
                    shown.add(Math.min(1 + k, shown.size()), new String[]{"Сегодня: " + pool.get(k)[0], pool.get(k)[1]});
                }
            }
        }
        final java.util.List<String[]> winning = shown;
        int shelfLimit = Prefs.fast() ? 6 : winning.size();   // быстрый режим: меньше полок — меньше запросов и видов
        for (int si = 0; si < winning.size() && si < shelfLimit; si++) {
            final String[] sh = winning.get(si);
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
                    // берём случайную из первых двух страниц выдачи и перемешиваем: полка не одна и та же изо дня в день
                    java.util.Random rnd = new java.util.Random(Prefs.homeSeed() * 31 + query.hashCode());
                    int page = Prefs.homeDaily() && !Prefs.fast() ? rnd.nextInt(2) : 0;   // быстрый режим: всегда первая страница
                    Models.Page<Models.Brief> p = Api.search(query, page, 24);
                    if (p.items.size() < 8 && page > 0) p = Api.search(query, 0, 24);
                    final java.util.List<Models.Brief> shown = new java.util.ArrayList<>(p.items);
                    if (Prefs.homeDaily()) java.util.Collections.shuffle(shown, rnd);
                    int cap = Prefs.fast() ? 12 : 18;      // быстрый режим: меньше карточек в полке
                    while (shown.size() > cap) shown.remove(shown.size() - 1);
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

    /** Плашка «Доступно обновление Витрины»: показывается, когда на GitHub вышел релиз новее установленного. */
    private void refreshBanner(Context c) {
        if (bannerBox == null) return;
        bannerBox.removeAllViews();
        final SelfUpdate.Release r = SelfUpdate.newer(c);
        if (r == null) return;
        LinearLayout bn = UI.row(c);
        bn.setPadding(UI.dp(14), UI.dp(10), UI.dp(14), UI.dp(10));
        UI.pressStroke(bn, T.accentSoft, T.accent, 14);
        bn.addView(UI.icon(c, Icons.UPDATE, T.accent, 22));
        TextView txt = UI.tv(c, "Доступно обновление Витрины " + r.tag, 14.5f, T.text, 1);
        txt.setSingleLine(true);
        txt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tp = UI.lp(0, UI.WRAP, 10, 0, 10, 0);
        tp.weight = 1f;
        bn.addView(txt, tp);
        bn.addView(UI.icon(c, Icons.CHEV_R, T.accent, 20));
        bn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (bannerFlow == null) { bannerFlow = new UpdateFlow(ctx, host); bannerFlow.start(); }
                bannerFlow.check();
            }
        });
        bannerBox.addView(bn, UI.lp(UI.MATCH, UI.WRAP, 16, 0, 16, 10));
    }

    /** Фоновая проверка релиза GitHub для плашки — внутри SelfUpdate есть ограничение частоты запросов. */
    private void checkBanner(Context c) {
        SelfUpdate.checkForBanner(c, new SelfUpdate.OnRelease() {
            @Override public void onRelease(SelfUpdate.Release r) { if (alive) refreshBanner(ctx); }
        });
    }

    @Override void onShow() {
        renderHistory(); renderFavs(); renderRecent();
        refreshBanner(ctx);
        checkBanner(ctx);
    }
    @Override void onDestroy() {
        alive = false;
        if (bannerFlow != null) bannerFlow.destroy();
    }
}
