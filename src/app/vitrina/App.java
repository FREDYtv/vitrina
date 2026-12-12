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
    static final ExecutorService io = Executors.newFixedThreadPool(6);
    static int visibleActivities = 0;

    @Override public void onCreate() {
        super.onCreate();
        inst = this;
        baseDensity = getResources().getDisplayMetrics().density;
        density = baseDensity;
        Prefs.init(this);
        applyMode();
        CrashLog.install(this);
        Img.trimAsync();
        Installer.cleanOldPackages(this);
    }

    static boolean inForeground() { return visibleActivities > 0; }
}
