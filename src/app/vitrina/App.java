package app.vitrina;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class App extends Application {
    static App inst;
    static float density = 1f;
    static float baseDensity = 1f;
    /** Масштаб интерфейса: 1 на смартфоне, больше на ТВ (экран далеко). */
    static float uiScale = 1f;

    /** Применяет выбранный режим (смартфон/ТВ) к размерам интерфейса. */
    static void applyMode() {
        uiScale = Prefs.isTv() ? 1.25f : 1f;
        density = baseDensity * uiScale;
    }
    static final Handler main = new Handler(Looper.getMainLooper());
    static volatile ExecutorService io;    // создаётся в onCreate и пересоздаётся при смене быстрого режима
    static int visibleActivities = 0;

    /** Размер пула фоновых потоков зависит от быстрого режима: 3 потока вместо 6. */
    static synchronized void applyFastMode() {
        ExecutorService old = io;
        io = Executors.newFixedThreadPool(Prefs.fast() ? 3 : 6);
        if (old != null) old.shutdown();      // старые задачи доработают, новые пойдут в новый пул
    }

    @Override public void onCreate() {
        super.onCreate();
        inst = this;
        baseDensity = getResources().getDisplayMetrics().density;
        density = baseDensity;
        Prefs.init(this);
        applyFastMode();
        applyMode();
        CrashLog.install(this);
        Img.trimAsync();
        Installer.cleanOldPackages(this);
    }

    static boolean inForeground() { return visibleActivities > 0; }
}
