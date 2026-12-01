package app.vitrina;

import java.util.List;

/** Избранное. */
public class Favs {
    private static final String KEY = "favs";

    static List<Models.Brief> list() { return BriefStore.list(KEY); }

    static boolean has(String pkg) {
        for (Models.Brief b : list()) if (b.pkg.equals(pkg)) return true;
        return false;
    }

    /** Возвращает true, если после вызова приложение в избранном. */
    static boolean toggle(Models.Brief b) {
        List<Models.Brief> l = list();
        boolean removed = false;
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).pkg.equals(b.pkg)) { l.remove(i); removed = true; }
        if (!removed) l.add(0, b);
        BriefStore.save(KEY, l);
        return !removed;
    }
}
