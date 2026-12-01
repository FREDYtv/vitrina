package app.vitrina;

/** Проверки UpdateMath: сравнение версий, контрольная сумма из релиза, очистка текста «что нового». Запуск: см. README.md. */
public class UpdateMathTest {
    private static int failed;

    private static void eq(Object exp, Object got, String what) {
        boolean ok = exp == null ? got == null : exp.equals(got);
        if (!ok) { failed++; System.out.println("FAIL " + what + ": ожидали [" + exp + "], получили [" + got + "]"); }
    }

    public static void main(String[] a) {
        // сравнение версий
        eq(true, UpdateMath.isNewer("v1.0.1", "1.0.0"), "1.0.1 > 1.0.0");
        eq(true, UpdateMath.isNewer("1.1.0", "1.0.9"), "1.1.0 > 1.0.9");
        eq(true, UpdateMath.isNewer("v2", "1.9.9"), "2 > 1.9.9");
        eq(true, UpdateMath.isNewer("1.0.10", "1.0.9"), "числа, а не строки: 1.0.10 > 1.0.9");
        eq(false, UpdateMath.isNewer("v1.0.0", "1.0.0"), "равные версии");
        eq(false, UpdateMath.isNewer("1.0", "1.0.0"), "1.0 == 1.0.0");
        eq(false, UpdateMath.isNewer("1.0.0", "1.0.1"), "старее не предлагаем");
        eq(false, UpdateMath.isNewer("nightly", "1.0.0"), "тег без номера не считается обновлением");
        eq(false, UpdateMath.isNewer(null, "1.0.0"), "null");
        eq(true, UpdateMath.isNewer("1.2.0-beta", "1.1.0"), "суффикс -beta отбрасывается");

        // контрольная сумма
        String h = "f90a7b3840e040b036b06145c52ea928bc95101502f75df8e5d303056539982a";
        eq(h, UpdateMath.sha256("sha256:" + h, null), "digest GitHub");
        eq(h, UpdateMath.sha256("SHA256:" + h.toUpperCase(), ""), "digest в верхнем регистре");
        eq(h, UpdateMath.sha256(null, "- Файл: `a.apk`\n- SHA-256 файла: `" + h + "`\n- SHA-256 сертификата подписи: `0C:E7:59`"), "сумма из текста релиза");
        eq(null, UpdateMath.sha256("sha256:abc", "ничего нет"), "битый digest и нет суммы в тексте");
        eq(null, UpdateMath.sha256(null, "SHA-256 сертификата: `" + h + "`"), "сумму сертификата за сумму файла не принимаем");
        eq(h, UpdateMath.sha256("sha256:zz", "SHA-256 файла: " + h), "битый digest, берём из текста");

        // отпечаток сертификата
        eq(true, UpdateMath.sameFingerprint("0C:E7:59", "0ce759"), "двоеточия и регистр");
        eq(false, UpdateMath.sameFingerprint("0C:E7:59", "0ce75a"), "разные отпечатки");
        eq(false, UpdateMath.sameFingerprint("", ""), "пустой не равен пустому");
        eq(false, UpdateMath.sameFingerprint(null, "0ce759"), "null");

        // текст «что нового»
        String body = "## Витрина 1.0.1\n\n**Что нового**\n- Ссылка на [исходники](https://x.y)\n- SHA-256 файла: `" + h + "`\nПроверка: `apksigner verify`\nИсходники этой версии — тег v1.0.1.";
        String n = UpdateMath.notes(body, 500);
        eq(true, n.contains("• Ссылка на исходники"), "маркер и ссылка упрощены");
        eq(false, n.contains("SHA-256"), "строки с суммами скрыты");
        eq(false, n.contains("apksigner"), "команды скрыты");
        eq(false, n.contains("**") || n.contains("`") || n.contains("#"), "markdown убран");
        eq(true, UpdateMath.notes(new String(new char[900]).replace('\0', 'я'), 100).endsWith("…"), "обрезка с многоточием");
        eq("", UpdateMath.notes(null, 10), "null");

        System.out.println(failed == 0 ? "OK: все проверки UpdateMath пройдены" : "ПРОВАЛЕНО проверок: " + failed);
        if (failed > 0) System.exit(1);
    }
}
