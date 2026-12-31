package app.vitrina;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Фоновая проверка обновлений на Android 4.4 (API 19–20): JobScheduler появился только в Android 5.0,
 * поэтому периодический запуск делает AlarmManager, а саму проверку выполняет сервис UpdateAlarmService.
 */
public class UpdateAlarm extends BroadcastReceiver {

    static void schedule(Context c) {
        if (Build.VERSION.SDK_INT >= 21) return;
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            PendingIntent pi = PendingIntent.getBroadcast(c, 71, new Intent(c, UpdateAlarm.class), UI.piImmutable());
            am.cancel(pi);
            int h = Prefs.bgHours();
            if (h <= 0) return;
            long period = h * 3600_000L;
            long first = System.currentTimeMillis() + period;
            am.setInexactRepeating(AlarmManager.RTC, first, period, pi);
        } catch (Throwable ignored) { }
    }

    @Override public void onReceive(Context c, Intent intent) {
        if (Build.VERSION.SDK_INT >= 21) return;
        if (intent != null && Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) { schedule(c); return; }   // после перезагрузки будильник заводится заново
        try { c.startService(new Intent(c, UpdateAlarmService.class)); } catch (Throwable ignored) { }
    }

    /** Одноразовая фоновая проверка под Android 4.x: скан + уведомление о новых версиях. */
    public static class UpdateAlarmService extends android.app.Service {
        @Override public android.os.IBinder onBind(Intent intent) { return null; }

        @Override public int onStartCommand(Intent intent, int flags, int startId) {
            App.io.execute(new Runnable() {
                @Override public void run() {
                    Updates.restore(UpdateAlarmService.this);
                    Updates.scanThen(UpdateAlarmService.this, new Runnable() {
                        @Override public void run() {
                            UpdateJob.notifyIfNew(UpdateAlarmService.this);
                            stopSelf();
                        }
                    });
                }
            });
            return START_NOT_STICKY;
        }
    }
}
