package app.vitrina;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Логика проверки обновлений Витрины без Android: сравнение версий, контрольная сумма из релиза, текст «что нового». Тест: tests/UpdateMathTest. */
final class UpdateMath {
    private UpdateMath() { }

    private static final Pattern NUM = Pattern.compile("(\\d+(?:\\.\\d+)*)");
    private static final Pattern HEX64 = Pattern.compile("^[0-9a-fA-F]{64}$");
    private static final Pattern IN_BODY = Pattern.compile("SHA-?256\\s+файла[^0-9a-fA-F]{0,20}([0-9a-fA-F]{64})",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** «v1.2.3», «1.2.3-beta» → [1, 2, 3]; всё после числовой части отбрасывается. */
    static int[] parse(String v) {
        if (v == null) return new int[0];
        Matcher m = NUM.matcher(v);
        if (!m.find()) return new int[0];
        String[] p = m.group(1).split("\\.");
        int[] r = new int[p.length];
        for (int i = 0; i < p.length; i++) {
            try { r[i] = Integer.parseInt(p[i]); } catch (NumberFormatException e) { r[i] = 0; }
        }
        return r;
    }

    /** true, если версия candidate строго новее current. Если версию из тега не удалось разобрать — false. */
    static boolean isNewer(String candidate, String current) {
        int[] a = parse(candidate), b = parse(current);
        if (a.length == 0) return false;
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? a[i] : 0, y = i < b.length ? b[i] : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    /**
     * SHA-256 файла: из поля digest GitHub («sha256:…») либо из текста релиза («SHA-256 файла: `…`»).
     * Возвращает 64 hex-символа в нижнем регистре или null, если сумму найти не удалось.
     */
    static String sha256(String digest, String body) {
        if (digest != null) {
            String d = digest.trim();
            if (d.toLowerCase(Locale.ROOT).startsWith("sha256:")) d = d.substring(7);
            if (HEX64.matcher(d).matches()) return d.toLowerCase(Locale.ROOT);
        }
        if (body != null) {
            Matcher m = IN_BODY.matcher(body);
            if (m.find()) return m.group(1).toLowerCase(Locale.ROOT);
        }
        return null;
    }

    /** Приводит markdown из описания релиза к простому тексту; строки с контрольными суммами и командами опускает. */
    static String notes(String body, int max) {
        if (body == null) return "";
        StringBuilder sb = new StringBuilder();
        for (String line : body.split("\\r?\\n")) {
            String l = line.trim();
            String low = l.toLowerCase(Locale.ROOT);
            if (l.isEmpty() || low.contains("sha-256") || low.contains("sha256") || low.contains("apksigner")
                    || low.startsWith("исходники этой версии")) continue;
            l = l.replace("**", "").replace("`", "").replaceFirst("^#+\\s*", "");
            if (l.startsWith("- ") || l.startsWith("* ")) l = "• " + l.substring(2);
            l = l.replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)", "$1");        // [текст](ссылка) → текст
            if (sb.length() > 0) sb.append('\n');
            sb.append(l);
        }
        String s = sb.toString().trim();
        return s.length() > max ? s.substring(0, max).trim() + "…" : s;
    }

    /** Ровно ли строка — отпечаток сертификата (с двоеточиями или без) указанного значения. */
    static boolean sameFingerprint(String a, String b) {
        if (a == null || b == null) return false;
        return a.replace(":", "").trim().equalsIgnoreCase(b.replace(":", "").trim()) && !a.trim().isEmpty();
    }
}
