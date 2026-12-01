package app.vitrina;

import java.util.List;

/** Недавно открытые приложения (последние 12). */
public class Recent {
    private static final String KEY = "recent";

    static List<Models.Brief> list() { return BriefStore.list(KEY); }

    static void push(Models.Brief b) {
        List<Models.Brief> l = list();
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).pkg.equals(b.pkg)) l.remove(i);
        l.add(0, b);
        while (l.size() > 12) l.remove(l.size() - 1);
        BriefStore.save(KEY, l);
    }

    static void clear() { Prefs.sp.edit().remove(KEY).apply(); }
}
