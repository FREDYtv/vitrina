package app.vitrina;

import java.io.File;
import java.io.FileOutputStream;

/** Проверки «чистой» логики RootInstaller без Android: сборка команд pm, разбор ответа, объяснения ошибок. */
public class RootInstallerTest {
    static int fails = 0;

    static void ok(String name, boolean cond) {
        System.out.println((cond ? "ok   " : "FAIL ") + name);
        if (!cond) fails++;
    }

    public static void main(String[] args) throws Exception {
        ok("quote: пусто", "''".equals(RootInstaller.quote("")));
        ok("quote: экранирование", "'a'\\''b'".equals(RootInstaller.quote("a'b")));
        ok("installCmd", "pm install -r -i app.vitrina '/data/app/x.apk'".equals(RootInstaller.installCmd("/data/app/x.apk")));
        ok("createCmd", "pm install-create -r -i app.vitrina -S 12345".equals(RootInstaller.createCmd(12345)));
        ok("commitCmd", "pm install-commit 42".equals(RootInstaller.commitCmd(42)));
        File f = File.createTempFile("vitrina-root", ".apk");
        try {
            try (FileOutputStream o = new FileOutputStream(f)) { o.write(new byte[2048]); }
            String want = "pm install-write -S 2048 7 base.apk " + RootInstaller.quote(f.getPath());
            ok("writeCmd", want.equals(RootInstaller.writeCmd(7, "base.apk", f)));
        } finally { f.delete(); }
        ok("parseSession", RootInstaller.parseSession("Success: created install session [1234]") == 1234);
        ok("parseSession: нет номера", RootInstaller.parseSession("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE]") == -1);
        ok("parseSession: null", RootInstaller.parseSession(null) == -1);
        ok("isSuccess", RootInstaller.isSuccess("Success") && !RootInstaller.isSuccess("Failure"));
        ok("explain: подпись", RootInstaller.explain("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE]").contains("Подпись отличается"));
        ok("explain: место", RootInstaller.explain("Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE]").contains("Не хватает места"));
        ok("explain: пусто", RootInstaller.explain("").contains("Не удалось установить"));
        ok("isBadFile: негодный", RootInstaller.isBadFile("Failure [INSTALL_PARSE_FAILED_NO_CERTIFICATES]"));
        ok("isBadFile: конфликт — не файл", !RootInstaller.isBadFile("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE]"));
        System.out.println(fails == 0 ? "ALL PASSED" : "FAILURES: " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
