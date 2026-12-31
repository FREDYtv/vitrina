package app.vitrina;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Полная страница «Безопасность» в стиле «О Витрине»: откуда берутся приложения, как проверяется файл, антивирусы, разрешения. */
public class SecurityScreen extends Screen {

    @Override View build(final Context c) {
        LinearLayout root = UI.col(c);
        root.addView(Comp.topBar(c, "Безопасность", new Runnable() { @Override public void run() { host.pop(); } }));
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = UI.col(c);
        col.setPadding(0, 0, 0, UI.dp(32));
        sv.addView(col);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        // --- шапка (как в «О Витрине») ---
        LinearLayout hero = UI.col(c);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(UI.dp(24), UI.dp(8), UI.dp(24), UI.dp(8));
        FrameLayout tile = new FrameLayout(c);
        android.graphics.drawable.GradientDrawable tileBg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{0xFF2FB37A, 0xFF0B7A53});
        tileBg.setCornerRadius(UI.dp(T.r(28)));
        tile.setBackground(tileBg);
        UI.roundClip(tile, 28);
        tile.addView(UI.icon(c, Icons.SHIELD, 0xFFFFFFFF, 56), new FrameLayout.LayoutParams(UI.dp(56), UI.dp(56), Gravity.CENTER));
        hero.addView(tile, new LinearLayout.LayoutParams(UI.dp(100), UI.dp(100)));
        hero.addView(UI.tv(c, "Безопасность", 28, T.text, 2), UI.lp(UI.WRAP, UI.WRAP, 0, 14, 0, 0));
        TextView tag = UI.tv(c, "Приложения — из RuStore, файлы проверяются до установки", 15.5f, T.text, 1);
        tag.setGravity(Gravity.CENTER);
        hero.addView(tag, UI.lp(UI.MATCH, UI.WRAP, 0, 12, 0, 0));
        col.addView(hero);

        TextView desc = UI.tv(c, "Витрина — не магазин и не хранит приложений у себя: она показывает каталог RuStore и скачивает файлы прямо с его серверов. "
                + "Витрина не добавляет, не изменяет и не подменяет APK — значит, и вирусу взяться неоткуда.", 14.5f, T.text2, 0);
        desc.setLineSpacing(0, 1.2f);
        desc.setGravity(Gravity.CENTER);
        col.addView(desc, UI.lp(UI.MATCH, UI.WRAP, 28, 8, 28, 0));

        // --- откуда берутся приложения ---
        col.addView(Cards.group(c, "Откуда берутся приложения"));
        LinearLayout src = Cards.card(c);
        Cards.row(c, src, Icons.SEARCH, "Напрямую из RuStore",
                "Описания, значки, скриншоты, отзывы и файлы Витрина запрашивает у серверов RuStore (backapi.rustore.ru и rustore.ru) — тех же, "
                + "что использует официальный магазин.", null, null);
        Cards.row(c, src, Icons.CHECK, "Оригинальные файлы",
                "Скачивается тот же APK, что отдаёт RuStore: Витрина ничего не хранит у себя, не добавляет в файлы своё и не подменяет их.", null, null);
        Cards.row(c, src, Icons.CLOSE, "Без рекламы и трекеров",
                "В Витрине нет рекламных баннеров, аналитики, трекеров и сторонних библиотек. История поиска и настройки остаются на устройстве.", null, null);
        col.addView(src);

        // --- как проверяется файл ---
        col.addView(Cards.group(c, "Как проверяется файл"));
        LinearLayout chk = Cards.card(c);
        Cards.row(c, chk, Icons.WIFI, "1. Защищённое соединение",
                "Файлы скачиваются с серверов RuStore по HTTPS.", null, null);
        Cards.row(c, chk, Icons.CHECK, "2. Контрольная сумма",
                "Перед установкой Витрина сверяет контрольную сумму (xxHash64) каждой части с той, что сообщил каталог RuStore. "
                + "Не совпало — файл удаляется, установка не начинается.", null, null);
        Cards.row(c, chk, Icons.SHIELD, "3. Системный установщик Android",
                "Приложение ставит сам Android (PackageInstaller) — только после вашего подтверждения. Он ещё раз проверяет подпись APK и совместимость "
                + "с устройством. Режим «Root» без окна подтверждения включается отдельно и только при наличии root-доступа.", null, null);
        Cards.row(c, chk, Icons.UPDATE, "4. Обновление самой Витрины",
                "Файл с GitHub ставится, только если совпали SHA-256 из описания релиза, имя пакета, версия новее установленной и подпись автора.", null, null);
        col.addView(chk);

        // --- антивирусы ---
        col.addView(Cards.group(c, "Почему антивирус может ругаться"));
        LinearLayout av = Cards.card(c);
        Cards.row(c, av, Icons.INFO, "Обычно это ложное срабатывание",
                "Иногда антивирусы и сервисы проверки (например, VirusTotal или отзывы на 4PDA) помечают Витрину или скачанные через неё APK "
                + "как «вирус» или «подозрительное приложение». Вот почему так бывает:", null, null);
        Cards.row(c, av, Icons.SHIELD, "Не из Google Play",
                "Витрина распространяется не через Google Play и подписана собственным ключом автора, а не ключом магазина.", null, null);
        Cards.row(c, av, Icons.UPDATE, "Просит установку APK",
                "Витрина запрашивает разрешение «Установка из неизвестных источников» и сама запускает установку — антивирусы относятся "
                + "к таким программам настороженно.", null, null);
        Cards.row(c, av, Icons.INFO, "Клиент RuStore",
                "Витрина обращается к RuStore, представляясь официальным клиентом (так же работает OpenStore, на котором она основана). "
                + "Подробности — в файле NOTICE.md в исходниках.", null, null);
        Cards.row(c, av, Icons.LIST, "Само приложение из каталога",
                "Скачанный APK — оригинальный файл RuStore, но и антивирус может ругаться на само приложение из каталога: например, если оно "
                + "использует упаковщик или ещё не проверено этим антивирусом.", null, null);
        col.addView(av);

        TextView note = UI.tv(c, "Если антивирус всё равно вызывает сомнения, не устанавливайте приложение: решение всегда за вами. "
                + "Исходный код Витрины открыт (GPLv3) — его можно проверить.", 13.5f, T.text2, 0);
        note.setLineSpacing(0, 1.15f);
        col.addView(note, UI.lp(UI.MATCH, UI.WRAP, 24, 14, 24, 0));

        // --- разрешения и системные настройки ---
        col.addView(Cards.group(c, "Разрешения"));
        LinearLayout perm = Cards.card(c);
        Cards.row(c, perm, Icons.SHIELD, "Установка из этого источника", "Системное разрешение устанавливать APK",
                Cards.value(c, MainActivity.canInstall(c) ? "Разрешена" : "Не разрешена"), new Runnable() {
                    @Override public void run() {
                        try { ctx.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.getPackageName()))); }
                        catch (Throwable t) { host.toast("Не удалось открыть настройки"); }
                    }
                });
        Cards.row(c, perm, Icons.BELL, "Уведомления", "Прогресс загрузки и запрос подтверждения установки", Cards.chevron(c), new Runnable() {
            @Override public void run() {
                try { ctx.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.getPackageName())); }
                catch (Throwable t) { host.toast("Не удалось открыть настройки"); }
            }
        });
        Cards.row(c, perm, Icons.CHECK, "Подпись и исходники", "Кем подписан этот APK и откуда взята Витрина", Cards.chevron(c), new Runnable() {
            @Override public void run() { host.push(new AboutScreen()); }
        });
        Cards.row(c, perm, Icons.SEARCH, "Проверить файл на VirusTotal", "Открыть сайт VirusTotal и загрузить туда APK или его хэш", Cards.chevron(c), new Runnable() {
            @Override public void run() {
                try { ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.virustotal.com/gui/home/upload"))); }
                catch (Throwable t) { host.toast("Нет приложения для открытия ссылки"); }
            }
        });
        col.addView(perm);

        return root;
    }
}
