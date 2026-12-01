package app.vitrina;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import java.io.File;
import java.util.Collections;
import android.widget.TextView;

/** Проверка и установка обновления Витрины с GitHub (строка в «Настройки → О приложении»). Состояние живёт, пока жив экран. */
final class UpdateFlow implements Installs.Listener {
    private final Context ctx;
    private final Host host;
    private TextView sub;
    private String status;
    private boolean busy, alive = true;

    UpdateFlow(Context ctx, Host host) {
        this.ctx = ctx;
        this.host = host;
        this.status = "Версия " + Util.installedVersionName(ctx, ctx.getPackageName()) + ". Нажмите, чтобы проверить релизы на GitHub";
    }

    String status() { return status; }
    /** Подпись строки пересоздаётся при перерисовке экрана: привязываем актуальную. */
    void attach(TextView t) { sub = t; }
    void start() { Installs.add(this); }
    void destroy() { alive = false; Installs.remove(this); }

    // ---------- обновление Витрины через GitHub ----------


    /** Результат установки самой Витрины (отказ, отмена диалога): показываем в подписи строки. */
    @Override public void onChange(String pkg, Installs.St st) {
        if (!alive || !pkg.equals(ctx.getPackageName())) return;
        if (st.kind == Installs.FAILED) { busy = false; setUpd("Не удалось установить: " + st.msg); }
        else if (st.kind == Installs.READY) { busy = false; setUpd("Установка отменена. Нажмите, чтобы проверить обновление ещё раз"); }
        else if (st.kind == Installs.INSTALLING && !st.msg.isEmpty()) setUpd(st.msg);
    }

    private void setUpd(String s) { status = s; if (sub != null) sub.setText(s); }

    private void post(Runnable r) { App.main.post(new Runnable() { @Override public void run() { if (alive) r.run(); } }); }

    void check() {
        if (busy) return;
        busy = true;
        setUpd("Проверка…");
        final Context app = ctx.getApplicationContext();
        App.io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final SelfUpdate.Release r = SelfUpdate.latest(app);
                    post(new Runnable() { @Override public void run() { busy = false; onLatest(r); } });
                } catch (final Throwable t) {
                    post(new Runnable() { @Override public void run() { busy = false; setUpd("Не удалось проверить: " + Http.friendly(t)); } });
                }
            }
        });
    }

    private void onLatest(final SelfUpdate.Release r) {
        String cur = Util.installedVersionName(ctx, ctx.getPackageName());
        if (!UpdateMath.isNewer(r.tag, cur)) {
            setUpd("Установлена последняя версия " + cur + " (на GitHub: " + r.tag + ")");
            return;
        }
        setUpd("Доступна версия " + r.tag + " (установлена " + cur + ")");
        boolean official = UpdateMath.sameFingerprint(Util.signatureSha256(ctx), SelfUpdate.RELEASE_SHA256);
        StringBuilder msg = new StringBuilder();
        if (!r.notes.isEmpty()) msg.append(r.notes).append("\n\n");
        msg.append("Файл: ").append(r.file.isEmpty() ? "нет APK в релизе" : r.file);
        if (r.size > 0) msg.append(" · ").append(Util.size(r.size));
        msg.append("\nИсточник: github.com/").append(SelfUpdate.REPO);
        msg.append("\nПеред установкой Витрина сверит контрольную сумму и подпись файла.");
        AlertDialog.Builder b = new AlertDialog.Builder(ctx).setTitle("Доступна версия " + r.tag).setNegativeButton("Позже", null);
        if (r.url.isEmpty()) {
            b.setMessage(msg.toString()).show();
        } else if (!official) {
            // установленная сборка подписана другим ключом: Android не даст поставить релиз поверх, обновлять через GitHub бессмысленно
            b.setMessage(msg + "\n\nЭта сборка подписана не релизным ключом проекта (отладочная или сторонняя), поэтому релиз поверх неё не встанет. "
                    + "Удалите эту версию и установите релиз вручную со страницы GitHub.").show();
        } else {
            b.setMessage(msg.toString()).setPositiveButton("Скачать и установить", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int w) { download(r); }
            }).show();
        }
    }

    private void download(final SelfUpdate.Release r) {
        if (!MainActivity.canInstall(ctx)) {
            MainActivity.askInstallPermission(host.activity());
            setUpd("Нужно разрешение на установку. Разрешите его и повторите");
            return;
        }
        busy = true;
        setUpd("Загрузка…");
        final Context app = ctx.getApplicationContext();
        App.io.execute(new Runnable() {
            private int lastPct = -1;
            @Override public void run() {
                try {
                    File apk = SelfUpdate.download(app, r, new SelfUpdate.Progress() {
                        @Override public void on(long done, long total) {
                            final int pct = total > 0 ? (int) Math.min(100, done * 100 / total) : -1;
                            if (pct == lastPct) return;
                            lastPct = pct;
                            post(new Runnable() { @Override public void run() { setUpd("Загрузка" + (pct >= 0 ? " " + pct + "%" : "…")); } });
                        }
                    });
                    post(new Runnable() { @Override public void run() { setUpd("Файл проверен. Подтвердите установку в системном окне"); } });
                    Installer.commit(app, app.getPackageName(), "Витрина", Collections.singletonList(apk));
                    post(new Runnable() { @Override public void run() { busy = false; } });
                } catch (final Throwable t) {
                    post(new Runnable() { @Override public void run() { busy = false; setUpd("Не удалось обновить: " + Http.friendly(t)); } });
                }
            }
        });
    }
}
