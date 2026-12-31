package app.vitrina;

import android.os.Looper;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Состояние загрузок и установок по пакетам. Слушатели вызываются в главном потоке. */
public class Installs {
    static final int IDLE = 0, PREPARING = 1, DOWNLOADING = 2, READY = 3, INSTALLING = 4, SUCCESS = 5, FAILED = 6, SAVED = 7;

    static class St {
        final int kind;
        long done, total;
        String msg = "";
        St(int kind) { this.kind = kind; }
        St(int kind, String msg) { this.kind = kind; this.msg = msg; }
        St(int kind, long done, long total) { this.kind = kind; this.done = done; this.total = total; }
        int percent() { return total > 0 ? (int) Math.min(100, done * 100 / total) : -1; }
        boolean busy() { return kind == PREPARING || kind == DOWNLOADING || kind == INSTALLING; }
    }

    interface Listener { void onChange(String pkg, St st); }

    private static final Map<String, St> states = new ConcurrentHashMap<>();
    private static final Map<String, List<File>> ready = new ConcurrentHashMap<>();
    private static final Set<String> cancelled = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static final List<Listener> listeners = new ArrayList<>();

    static St get(String pkg) {
        St s = states.get(pkg);
        return s == null ? new St(IDLE) : s;
    }

    static void set(final String pkg, final St st) {
        if (Looper.myLooper() == Looper.getMainLooper()) apply(pkg, st);
        else App.main.post(new Runnable() { @Override public void run() { apply(pkg, st); } });
    }

    private static void apply(String pkg, St st) {
        states.put(pkg, st);
        for (Listener l : new ArrayList<>(listeners)) l.onChange(pkg, st);
    }

    static void add(Listener l) { if (!listeners.contains(l)) listeners.add(l); }
    static void remove(Listener l) { listeners.remove(l); }

    static void cancel(String pkg) {
        cancelled.add(pkg);
        DownloadService.abort(pkg);      // разорвать соединения: отмена срабатывает сразу, а не после таймаута чтения
        RootInstaller.cancel(pkg);       // и прервать установку под root, если она идёт
    }
    static boolean isCancelled(String pkg) { return cancelled.contains(pkg); }
    static void clearCancel(String pkg) { cancelled.remove(pkg); }

    private static final Map<String, Integer> sessions = new ConcurrentHashMap<>();
    static void setSession(String pkg, int id) { sessions.put(pkg, id); }
    static Integer sessionOf(String pkg) { return sessions.get(pkg); }
    static void clearSession(String pkg) { sessions.remove(pkg); }

    /** Пакеты, у которых сейчас висит состояние «Установка» (вызывать из главного потока). */
    static List<String> installing() {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, St> e : states.entrySet()) if (e.getValue().kind == INSTALLING) out.add(e.getKey());
        return out;
    }

    static void putReady(String pkg, List<File> files) { ready.put(pkg, files); }
    static List<File> takeReady(String pkg) { return ready.remove(pkg); }
}
