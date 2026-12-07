package app.vitrina;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import java.io.File;
import java.util.List;

/** Принимает результат сессии установки и показывает системный диалог подтверждения. */
public class InstallReceiver extends BroadcastReceiver {
    static final String ACTION = "app.vitrina.INSTALL_RESULT";

    @Override public void onReceive(Context c, Intent intent) {
        String pkg = intent.getStringExtra("pkg");
        String label = intent.getStringExtra("label");
        if (pkg == null) return;
        if (label == null) label = pkg;
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);

        switch (status) {
            case PackageInstaller.STATUS_PENDING_USER_ACTION: {
                Installs.set(pkg, new Installs.St(Installs.INSTALLING, "Подтвердите установку"));
                @SuppressWarnings("deprecation")
                Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm == null) {
                    Installs.set(pkg, new Installs.St(Installs.FAILED, "Система не показала окно подтверждения. Повторите установку."));
                    return;
                }
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (App.inForeground()) {
                    try { c.startActivity(confirm); return; } catch (Throwable ignored) { }
                }
                // Приложение свёрнуто — система может не пустить диалог сама, поэтому даём уведомление.
                Installer.notifyAction(c, pkg, label, "Нажмите, чтобы подтвердить установку", confirm);
                break;
            }
            case PackageInstaller.STATUS_SUCCESS:
                c.getSystemService(NotificationManager.class).cancel(pkg.hashCode());
                Installs.set(pkg, new Installs.St(Installs.SUCCESS));
                Installs.clearSession(pkg);
                ApkCache.keepOrDelete(c, pkg);
                if (!App.inForeground()) {
                    Installer.notifyDone(c, pkg, label, "Установлено", Installer.openAppIntent(c, pkg));
                }
                break;
            case PackageInstaller.STATUS_FAILURE_ABORTED: {
                // Пользователь закрыл диалог: файлы оставляем, чтобы повторить без новой загрузки.
                c.getSystemService(NotificationManager.class).cancel(pkg.hashCode());
                Installs.clearSession(pkg);
                List<File> files = Installer.listFiles(c, pkg);
                if (files.isEmpty()) {
                    Installs.set(pkg, new Installs.St(Installs.IDLE));
                } else {
                    Installs.putReady(pkg, files);
                    Installs.set(pkg, new Installs.St(Installs.READY));
                }
                break;
            }
            default: {
                String m = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                Installs.set(pkg, new Installs.St(Installs.FAILED,
                        explain(status, m)));
                Installs.clearSession(pkg);
                // Файл негодный — удаляем. В остальных случаях (не хватило места, конфликт версий, запрет) он остаётся:
                // после освобождения места или удаления старой версии повтор не потребует новой загрузки
                if (status == PackageInstaller.STATUS_FAILURE_INVALID || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE) {
                    Installer.deleteRec(Installer.workDir(c, pkg));
                }
            }
        }
    }

    private static String explain(int status, String m) {
        switch (status) {
            case PackageInstaller.STATUS_FAILURE_CONFLICT:
                return "Конфликт: установленная версия подписана другим ключом. Удалите её и повторите.";
            case PackageInstaller.STATUS_FAILURE_INCOMPATIBLE:
                return "Приложение несовместимо с этим устройством.";
            case PackageInstaller.STATUS_FAILURE_STORAGE:
                return "Недостаточно места на устройстве.";
            case PackageInstaller.STATUS_FAILURE_BLOCKED:
                return "Установка заблокирована системой или политикой устройства.";
            case PackageInstaller.STATUS_FAILURE_INVALID:
                return "Файл приложения повреждён.";
            default:
                return (m == null || m.isEmpty()) ? "Не удалось установить (код " + status + ")" : m;
        }
    }
}
