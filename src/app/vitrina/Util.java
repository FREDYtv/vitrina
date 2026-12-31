package app.vitrina;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import java.util.Locale;

public class Util {
    static String size(long b) {
        if (b <= 0) return "—";
        if (b < 1024) return b + " Б";
        double mb = b / 1048576.0;
        if (mb >= 1024) return String.format(new Locale("ru"), "%.1f ГБ", mb / 1024);
        if (mb >= 10) return String.format(new Locale("ru"), "%.0f МБ", mb);
        if (mb >= 1) return String.format(new Locale("ru"), "%.1f МБ", mb);
        return String.format(new Locale("ru"), "%.0f КБ", b / 1024.0);
    }

    static String count(long n) {
        if (n >= 1_000_000) return String.format(new Locale("ru"), "%.1f млн", n / 1_000_000.0).replace(",0 ", " ");
        if (n >= 1000) return String.format(new Locale("ru"), "%.1f тыс.", n / 1000.0).replace(",0 ", " ");
        return String.valueOf(n);
    }

    static String rating(double d) { return String.format(new Locale("ru"), "%.1f", d); }

    private static final String[] MONTHS = {"января", "февраля", "марта", "апреля", "мая", "июня",
            "июля", "августа", "сентября", "октября", "ноября", "декабря"};

    /** ISO-дата (2025-03-14T...) в «14 марта 2025». */
    static String date(String iso) {
        if (iso == null || iso.length() < 10) return "";
        try {
            int y = Integer.parseInt(iso.substring(0, 4));
            int m = Integer.parseInt(iso.substring(5, 7));
            int d = Integer.parseInt(iso.substring(8, 10));
            return d + " " + MONTHS[m - 1] + " " + y;
        } catch (Exception e) { return ""; }
    }

    static String androidName(int sdk) {
        if (sdk <= 0) return "";
        if (sdk >= 33) return "Android " + (sdk - 20);
        if (sdk == 32) return "Android 12L";
        if (sdk >= 28) return "Android " + (sdk - 19);
        if (sdk == 27) return "Android 8.1";
        if (sdk == 26) return "Android 8.0";
        if (sdk == 25) return "Android 7.1";
        if (sdk == 24) return "Android 7.0";
        if (sdk == 23) return "Android 6.0";
        if (sdk == 22) return "Android 5.1";
        if (sdk == 21) return "Android 5.0";
        if (sdk == 20) return "Android 4.4W";
        if (sdk == 19) return "Android 4.4";
        return "API " + sdk;
    }

    /** Версия установленного приложения или -1, если его нет (или оно скрыто от нас). */
    static long installedVersion(Context c, String pkg) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(pkg, 0);
            return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return -1;
        } catch (Exception e) {
            return -1;
        }
    }

    static String installedVersionName(Context c, String pkg) {
        try { return c.getPackageManager().getPackageInfo(pkg, 0).versionName; }
        catch (Exception e) { return ""; }
    }

    static void hideKeyboard(View v) {
        InputMethodManager imm = (InputMethodManager) v.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    static void showKeyboard(View v) {
        v.requestFocus();
        InputMethodManager imm = (InputMethodManager) v.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT);
    }

    /** SHA-256 сертификата, которым подписан установленный APK, в виде AA:BB:… */
    static String signatureSha256(Context c) {
        try {
            PackageManager pm = c.getPackageManager();
            byte[] cert;
            if (Build.VERSION.SDK_INT >= 28) {
                PackageInfo pi = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
                cert = pi.signingInfo.getApkContentsSigners()[0].toByteArray();
            } else {
                @SuppressWarnings("deprecation")
                PackageInfo pi = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNATURES);
                cert = pi.signatures[0].toByteArray();
            }
            byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(cert);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < d.length; i++) { if (i > 0) sb.append(':'); sb.append(String.format("%02X", d[i])); }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** SHA-256 подписи установленного приложения (любого пакета), AA:BB:… или null. */
    static String signatureSha256Of(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            byte[] cert;
            if (Build.VERSION.SDK_INT >= 28) {
                PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES);
                if (pi.signingInfo == null) return null;
                android.content.pm.Signature[] sigs = pi.signingInfo.getApkContentsSigners();
                if (sigs == null || sigs.length == 0) return null;
                cert = sigs[0].toByteArray();
            } else {
                @SuppressWarnings("deprecation")
                PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES);
                if (pi.signatures == null || pi.signatures.length == 0) return null;
                cert = pi.signatures[0].toByteArray();
            }
            return sha256Hex(cert);
        } catch (Throwable t) { return null; }
    }

    /** SHA-256 подписи скачанного APK-файла, AA:BB:… или null. */
    static String apkSignatureSha256(Context c, java.io.File apk) {
        try {
            @SuppressWarnings("deprecation")
            PackageInfo pi = c.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNATURES);
            if (pi == null || pi.signatures == null || pi.signatures.length == 0) return null;
            return sha256Hex(pi.signatures[0].toByteArray());
        } catch (Throwable t) { return null; }
    }

    private static String sha256Hex(byte[] cert) throws Exception {
        byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(cert);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.length; i++) { if (i > 0) sb.append(':'); sb.append(String.format("%02X", d[i])); }
        return sb.toString();
    }

    static void copy(Context c, String label, String text) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text));
    }

    /** Это телевизор или приставка (Android TV / Google TV)? Нужно только для подсказки при первом выборе режима. */
    static boolean isTvDevice(Context c) {
        try {
            android.app.UiModeManager um = (android.app.UiModeManager) c.getSystemService(Context.UI_MODE_SERVICE);
            if (um != null && um.getCurrentModeType() == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION) return true;
            return c.getPackageManager().hasSystemFeature("android.software.leanback");
        } catch (Throwable t) { return false; }
    }

    static boolean isMetered(Context c) {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            return cm != null && cm.isActiveNetworkMetered();
        } catch (Exception e) { return false; }
    }

    static long dirSize(java.io.File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long n = 0;
        java.io.File[] ch = f.listFiles();
        if (ch != null) for (java.io.File x : ch) n += dirSize(x);
        return n;
    }
}
