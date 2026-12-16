package app.vitrina;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Каталог для ТВ: берём только приложения, которые сам RuStore помечает как подходящие для телевизора
 * (см. {@link TvSignals}). Если в списке нет нужных сведений, карточка приложения догружается; результат помнится.
 */
final class TvCatalog {
    private TvCatalog() { }

    private static final Map<String, Integer> cache = Collections.synchronizedMap(new LinkedHashMap<String, Integer>(256, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Integer> e) { return size() > 800; }
    });
    private static volatile boolean signalsSeen;

    /** Хоть раз видели, что RuStore сообщает о поддержке ТВ: тогда отсутствие пометки значит «не для ТВ». */
    static boolean determined() { return signalsSeen; }

    static void sawSignals() { signalsSeen = true; }

    /** 1 — подходит для ТВ, 0 — нет, -1 — неизвестно. */
    static int state(Models.Brief b) {
        Integer v = cache.get(b.pkg);
        return v != null ? v : b.tv;
    }

    static void note(String pkg, TvSignals s) {
        if (s == null) return;
        if (s.sawKeys) signalsSeen = true;
        cache.put(pkg, s.isTv() ? 1 : 0);
    }

    /** Нужно ли скрывать приложение: каталог ТВ включён в режиме «только для ТВ», и приложение явно не подходит. */
    static boolean hidden(Models.Brief b) {
        if (!Prefs.catalogTv() || !Prefs.tvOnly() || !signalsSeen) return false;
        return state(b) != 1;
    }

    /** Определяет пригодность для ТВ; недостающие сведения догружает (не вызывать из главного потока). */
    static void resolve(List<Models.Brief> items) {
        List<Models.Brief> todo = new ArrayList<>();
        for (Models.Brief b : items) {
            if (b.tv >= 0) { cache.put(b.pkg, b.tv); signalsSeen = true; }
            else if (!cache.containsKey(b.pkg)) todo.add(b);
        }
        if (todo.isEmpty()) return;
        if (todo.size() > 14) todo = new ArrayList<>(todo.subList(0, 14));
        ExecutorService ex = Executors.newFixedThreadPool(Math.min(4, todo.size()));
        for (final Models.Brief b : todo) {
            ex.execute(new Runnable() {
                @Override public void run() {
                    try { note(b.pkg, Api.info(b.pkg).tvs); } catch (Throwable ignored) { }
                }
            });
        }
        ex.shutdown();
        try { ex.awaitTermination(25, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    /** Список без скрытых приложений (если ТВ-каталог ещё нечем подтвердить, список не трогаем). */
    static List<Models.Brief> filter(List<Models.Brief> items) {
        List<Models.Brief> out = new ArrayList<>();
        for (Models.Brief b : items) if (!hidden(b)) out.add(b);
        return out;
    }
}
