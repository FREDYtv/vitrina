package app.vitrina;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class App extends Application {
    static App inst;
    static float density = 1f;
    static final Handler main = new Handler(Looper.getMainLooper());
    static final ExecutorService io = Executors.newFixedThreadPool(6);
    static int visibleActivities = 0;

    @Override public void onCreate() {
        super.onCreate();
        inst = this;
        density = getResources().getDisplayMetrics().density;
        Prefs.init(this);
        CrashLog.install(this);
        Img.trimAsync();
        Installer.cleanOldPackages(this);
    }

    static boolean inForeground() { return visibleActivities > 0; }
}
