package app.vitrina;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;

/** Проверка связи с RuStore для случаев, когда каталог не загружается. */
public class Diag {
    static String run(Context c) {
        StringBuilder sb = new StringBuilder();
        sb.append("Витрина ").append(Util.installedVersionName(c, c.getPackageName())).append("\n");
        sb.append("Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("Устройство в запросах: ").append(Http.deviceId().substring(0, 8)).append("…\n\n");

        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (Build.VERSION.SDK_INT >= 23) {
                Network n = cm.getActiveNetwork();
                NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
                if (nc == null) sb.append("Сеть: нет подключения\n");
                else {
                    String type = nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi‑Fi"
                            : nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "мобильная" : "другая";
                    sb.append("Сеть: ").append(type).append(nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ? ", включён VPN" : "").append("\n");
                }
            } else {
                // Android 4.x–5.x (до API 23): getActiveNetwork/getNetworkCapabilities недоступны
                @SuppressWarnings("deprecation")
                android.net.NetworkInfo ni = cm.getActiveNetworkInfo();
                if (ni == null || !ni.isConnected()) sb.append("Сеть: нет подключения\n");
                else sb.append("Сеть: ").append(ni.getType() == ConnectivityManager.TYPE_WIFI ? "Wi‑Fi"
                        : ni.getType() == ConnectivityManager.TYPE_MOBILE ? "мобильная" : "другая").append("\n");
            }
        } catch (Throwable t) { sb.append("Сеть: не удалось определить\n"); }

        long t0 = System.currentTimeMillis();
        boolean sig = Http.refreshSignature();
        sb.append("Подпись запросов: ").append(sig ? "получена" : "НЕ получена (сервер не выдал nonce)")
                .append(" · ").append(System.currentTimeMillis() - t0).append(" мс\n");

        t0 = System.currentTimeMillis();
        try {
            Models.Page<Models.Brief> p = Api.search("мессенджер", 0, 1);
            sb.append("Каталог: работает, найдено ").append(p.total).append(" · ").append(System.currentTimeMillis() - t0).append(" мс\n");
        } catch (Throwable t) {
            sb.append("Каталог: ошибка — ").append(Http.friendly(t));
            if (t instanceof Http.HttpError) sb.append(" [HTTP ").append(((Http.HttpError) t).code).append("]");
            sb.append("\n");
        }

        sb.append("\n");
        if (!sig) sb.append("Подсказка: без подписи RuStore, скорее всего, отклонит запросы. Попробуйте другую сеть (без VPN) или «Сбросить сетевую сессию».");
        else sb.append("Если каталог не работает при исправной подписи — возможно, RuStore сменил схему проверки клиентов.");
        return sb.toString();
    }
}
