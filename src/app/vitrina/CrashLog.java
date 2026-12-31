package app.vitrina;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Build;
import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Ловит необработанные исключения и сохраняет отчёт, который можно скопировать при следующем запуске. */
public class CrashLog {
    static File file(Context c) { return new File(c.getFilesDir(), "crash.txt"); }

    static void install(final Context app) {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                try {
                    StringWriter sw = new StringWriter();
                    e.printStackTrace(new PrintWriter(sw));
                    String ver = Util.installedVersionName(app, app.getPackageName());
                    String head = "Витрина " + ver + " · " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())
                            + "\nAndroid " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + "), "
                            + Build.MANUFACTURER + " " + Build.MODEL + "\nПоток: " + t.getName() + "\n\n";
                    String body = sw.toString();
                    if (body.length() > 12000) body = body.substring(0, 12000);
                    try (FileWriter w = new FileWriter(file(app), false)) { w.write(head + body); }
                } catch (Throwable ignored) { }
                if (prev != null) prev.uncaughtException(t, e);
            }
        });
    }

    static boolean exists(Context c) { return file(c).exists() && file(c).length() > 0; }

    static String read(Context c) {
        try {
            java.io.FileInputStream in = new java.io.FileInputStream(file(c));
            return Http.readAll(in);
        } catch (Throwable t) { return ""; }
    }

    static void clear(Context c) { file(c).delete(); }

    /** Если прошлый запуск закончился ошибкой — предлагаем скопировать отчёт. */
    static void askIfAny(final Activity a) {
        if (!exists(a)) return;
        showReport(a, "Приложение закрылось с ошибкой",
                "Скопируйте отчёт и отправьте разработчику — так ошибку проще найти.");
    }

    static void showReport(final Activity a, String title, String lead) {
        final String txt = read(a);
        String preview = txt.length() > 700 ? txt.substring(0, 700) + "…" : txt;
        new AlertDialog.Builder(a).setTitle(title).setMessage(lead + "\n\n" + preview)
                .setPositiveButton("Скопировать", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Util.copy(a, "Отчёт об ошибке", txt);
                        android.widget.Toast.makeText(a, "Отчёт скопирован", android.widget.Toast.LENGTH_SHORT).show();
                        clear(a);
                    }
                })
                .setNeutralButton("Отправить", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(Intent.EXTRA_SUBJECT, "Отчёт об ошибке Витрины")
                                    .putExtra(Intent.EXTRA_TEXT, txt);
                            a.startActivity(Intent.createChooser(i, "Отправить отчёт"));
                        } catch (Throwable ignored) { }
                        clear(a);
                    }
                })
                .setNegativeButton("Удалить", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { clear(a); }
                }).show();
    }
}
