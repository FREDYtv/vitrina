package app.vitrina;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Периодическая фоновая проверка обновлений: если появились новые версии — одно уведомление. */
public class UpdateJob extends JobService {
    static final int ID = 7001;

    static void schedule(Context c, boolean force) {
        if (Build.VERSION.SDK_INT < 21) return;                     // JobScheduler появился в Android 5.0
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            int h = Prefs.bgHours();
            if (h <= 0) { js.cancel(ID); return; }
            long period = h * 3600_000L;
            int net = Prefs.wifiOnly() ? JobInfo.NETWORK_TYPE_UNMETERED : JobInfo.NETWORK_TYPE_ANY;
            JobInfo cur = Build.VERSION.SDK_INT >= 24 ? js.getPendingJob(ID) : null;   // getPendingJob появился в Android 7.0
            if (!force && cur != null && cur.getIntervalMillis() == period && cur.getNetworkType() == net) return;
            js.schedule(new JobInfo.Builder(ID, new ComponentName(c, UpdateJob.class))
                    .setRequiredNetworkType(net).setPeriodic(period).setPersisted(true).build());
        } catch (Throwable ignored) { }
    }

    @Override public boolean onStartJob(final JobParameters params) {
        Updates.scanThen(this, new Runnable() {
            @Override public void run() {
                notifyIfNew(UpdateJob.this);
                jobFinished(params, false);
            }
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) { return false; }

    /** Уведомляем только о версиях, о которых ещё не сообщали, — чтобы не повторяться при каждой проверке. */
    static void notifyIfNew(Context c) {
        try {
            List<String> keys = new ArrayList<>();
            for (Updates.Item it : Updates.updates) keys.add(it.info.pkg + ":" + it.info.versionCode);
            Set<String> old = new HashSet<>(Arrays.asList(Prefs.notified().split(",")));
            boolean fresh = false;
            for (String k : keys) if (!old.contains(k)) fresh = true;
            Prefs.setNotified(android.text.TextUtils.join(",", keys));
            if (!fresh || keys.isEmpty() || App.inForeground()) return;   // при открытом приложении список и так виден — не мешаем уведомлением

            StringBuilder names = new StringBuilder();
            for (int i = 0; i < Math.min(3, Updates.updates.size()); i++) {
                if (i > 0) names.append(", ");
                names.append(Updates.updates.get(i).info.name);
            }
            if (Updates.updates.size() > 3) names.append(" и ещё ").append(Updates.updates.size() - 3);

            Installer.ensureChannels(c);
            PendingIntent pi = PendingIntent.getActivity(c, 11,
                    new Intent(c, MainActivity.class).putExtra("open_tab", 1).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT | UI.piImmutable());
            Notification n = Installer.color(Installer.builder(c, Installer.CH_UPD).setSmallIcon(R.drawable.ic_notify), 0xFF0A6EFF)
                    .setLargeIcon(Installer.largeIcon(c))
                    .setContentTitle("Доступны обновления: " + Updates.updates.size())
                    .setContentText(names.toString())
                    .setContentIntent(pi).setAutoCancel(true).build();
            Installer.nm(c).notify(7002, n);
        } catch (Throwable ignored) { }
    }
}
