package app.vitrina;

/** Разбор ссылок RuStore без Android: проверяет чистую функцию Links.parseUrl(). */
public class LinksTest {
    static int fails = 0;

    static void ok(String name, boolean cond) {
        System.out.println((cond ? "ok   " : "FAIL ") + name);
        if (!cond) fails++;
    }

    static String pkg(String url) {
        Links.Target t = Links.parseUrl(url);
        return t == null ? null : t.pkg;
    }

    public static void main(String[] args) {
        ok("каталог www", "ru.vk.store".equals(pkg("https://www.rustore.ru/catalog/app/ru.vk.store")));
        ok("каталог без www и с хвостом", "ru.vk.store".equals(pkg("https://rustore.ru/catalog/app/ru.vk.store?ysclid=abc")));
        ok("apps.rustore.ru", "com.example.app".equals(pkg("https://apps.rustore.ru/app/com.example.app")));
        ok("instruction", "ru.vk.store".equals(pkg("https://www.rustore.ru/instruction?utm_campaign=ru.vk.store")));
        ok("чужой домен", pkg("https://example.com/catalog/app/ru.vk.store") == null);
        ok("плохой пакет (пробел)", pkg("https://www.rustore.ru/catalog/app/not a package") == null);
        ok("короткий путь", pkg("https://www.rustore.ru/") == null);
        ok("мусор и null", pkg("::не url::") == null && pkg(null) == null);
        System.out.println(fails == 0 ? "ALL PASSED" : "FAILURES: " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
