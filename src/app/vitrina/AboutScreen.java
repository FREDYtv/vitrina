package app.vitrina;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import java.io.File;
import java.util.Collections;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class AboutScreen extends Screen implements Installs.Listener {
    private TextView updSub;          // строка-подпись у «Проверить обновление Витрины»
    private boolean updBusy, alive = true;

    @Override View build(final Context c) {
        LinearLayout root = UI.col(c);
        root.addView(Comp.topBar(c, "О приложении", new Runnable() { @Override public void run() { host.pop(); } }));
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = UI.col(c);
        col.setPadding(0, 0, 0, UI.dp(32));
        sv.addView(col);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        // --- шапка ---
        LinearLayout hero = UI.col(c);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(UI.dp(24), UI.dp(8), UI.dp(24), UI.dp(8));
        FrameLayout tile = new FrameLayout(c);
        tile.setBackground(UI.shape(0xFF4C5BD4, 28));
        UI.roundClip(tile, 28);
        ImageView logo = new ImageView(c);
        logo.setImageResource(R.mipmap.ic_launcher_fg);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        tile.addView(logo, new FrameLayout.LayoutParams(UI.dp(150), UI.dp(150), Gravity.CENTER));
        hero.addView(tile, new LinearLayout.LayoutParams(UI.dp(100), UI.dp(100)));
        hero.addView(UI.tv(c, "Витрина", 28, T.text, 2), UI.lp(UI.WRAP, UI.WRAP, 0, 14, 0, 0));
        String ver = Util.installedVersionName(c, c.getPackageName());
        long code = Util.installedVersion(c, c.getPackageName());
        hero.addView(UI.tv(c, "Версия " + ver + (code > 0 ? " (" + code + ")" : ""), 14, T.text2, 0), UI.lp(UI.WRAP, UI.WRAP, 0, 2, 0, 0));
        TextView tag = UI.tv(c, "Неофициальный клиент каталога RuStore", 15.5f, T.text, 1);
        tag.setGravity(Gravity.CENTER);
        hero.addView(tag, UI.lp(UI.MATCH, UI.WRAP, 0, 12, 0, 0));
        col.addView(hero);

        TextView desc = UI.tv(c, "Витрина — лёгкое нативное приложение для поиска, установки и обновления программ из каталога RuStore. "
                + "Никаких аккаунтов, баннеров и навязчивых рекомендаций: только каталог, ваши запросы и ваш выбор.", 14.5f, T.text2, 0);
        desc.setLineSpacing(0, 1.2f);
        desc.setGravity(Gravity.CENTER);
        col.addView(desc, UI.lp(UI.MATCH, UI.WRAP, 28, 8, 28, 0));

        // --- принципы ---
        col.addView(Cards.group(c, "Наши принципы"));
        LinearLayout pr = Cards.card(c);
        Cards.row(c, pr, Icons.CLOSE, "Без рекламы", "Никаких баннеров, платной выдачи и продвигаемых приложений. Результаты поиска — ровно как в каталоге.", null, null);
        Cards.row(c, pr, Icons.SHIELD, "Без аналитики и трекеров", "Нет SDK статистики и сторонних библиотек. Приложение обращается только к серверам RuStore. "
                + "История поиска хранится лишь на устройстве.", null, null);
        Cards.row(c, pr, Icons.CHECK, "Проверка файлов", "Перед установкой контрольная сумма (xxHash64) сверяется с данными каталога. "
                + "Ставит приложения системный установщик Android — только с вашего подтверждения.", null, null);
        Cards.row(c, pr, Icons.UPDATE, "Быстро и легко", "Нативное приложение меньше 200 КБ без сторонних библиотек: мгновенный запуск, минимум батареи и памяти.", null, null);
        Cards.row(c, pr, Icons.LIST, "Открытый код", "Лицензия GPLv3: код можно читать, менять и собирать самостоятельно. "
                + "Основа — открытый клиент OpenStore (автор mi6e4ka, GPLv3).", null, null);
        col.addView(pr);

        // --- как работает ---
        col.addView(Cards.group(c, "Как это работает"));
        LinearLayout how = Cards.card(c);
        Cards.row(c, how, Icons.SEARCH, "Данные из первых рук", "Описания, скриншоты, оценки, отзывы и файлы берутся напрямую из каталога RuStore. "
                + "Витрина не хранит копий и сама не является магазином.", null, null);
        Cards.row(c, how, Icons.INFO, "Как Витрина представляется RuStore", "Чтобы каталог открывался, запросы подписываются ключом официального приложения RuStore "
                + "и оформляются как запросы официального клиента (заголовки, версия, идентификатор устройства). Так же работает OpenStore, на котором основана Витрина. "
                + "Эти значения принадлежат RuStore, а не авторам Витрины.", null, null);
        Cards.row(c, how, Icons.INFO, "Идентификатор устройства", "Случайный, хранится только на телефоне, не связан с аккаунтом, номером или рекламным ID. "
                + "Сбросить его можно в настройках.", null, null);
        Cards.row(c, how, Icons.SHIELD, "Сертификат Минцифры", "Внутри лежит сертификат «Russian Trusted Sub CA», нужный для значков и загрузок с rustore.ru. "
                + "Он доверяется только для домена rustore.ru и действует до 6 марта 2027.", null, null);
        col.addView(how);

        // --- важно ---
        col.addView(Cards.group(c, "Важно знать"));
        LinearLayout warn = Cards.card(c);
        Cards.row(c, warn, Icons.INFO, "Неофициальный клиент", "Витрина не связана с VK и RuStore и ими не одобрена. Приложения в каталоге проходят проверку на вирусы и опасные разрешения, "
                + "однако ответственность за установленное остаётся на пользователе.", null, null);
        Cards.row(c, warn, Icons.INFO, "Может перестать работать", "RuStore вправе изменить проверку клиентов или закрыть доступ в любой момент. "
                + "Такое использование может не соответствовать правилам RuStore — решайте сами, нужен ли вам такой клиент.", null, null);
        col.addView(warn);

        // --- поддержка (показывается, только если заполнен Support.ITEMS) ---
        if (Support.ITEMS.length > 0) {
            col.addView(Cards.group(c, "Поддержать проект"));
            LinearLayout sup = Cards.card(c);
            Cards.row(c, sup, Icons.HEART, "Витрина бесплатна",
                    "Приложение без рекламы и платных функций. Если оно оказалось полезным, можно добровольно поддержать разработчика — это ни на что не влияет.", null, null);
            for (final String[] it : Support.ITEMS) {
                final boolean copy = "copy".equals(it[2]);
                Cards.row(c, sup, Icons.HEART, it[0], copy ? it[1] : "Открыть ссылку", copy ? null : Cards.chevron(c), new Runnable() {
                    @Override public void run() {
                        if (copy) {
                            android.content.ClipboardManager cm = (android.content.ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(android.content.ClipData.newPlainText(it[0], it[1]));
                            host.toast("Скопировано");
                        } else {
                            try { ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(it[1]))); }
                            catch (Throwable t) { host.toast("Нет приложения для открытия ссылки"); }
                        }
                    }
                });
            }
            col.addView(sup);
        }

        // --- ссылки ---
        col.addView(Cards.group(c, "Ещё"));
        LinearLayout more = Cards.card(c);
        View updRow = Cards.row(c, more, Icons.UPDATE, "Проверить обновление Витрины",
                "Версия " + Util.installedVersionName(c, c.getPackageName()) + ". Нажмите, чтобы проверить релизы на GitHub",
                Cards.chevron(c), new Runnable() { @Override public void run() { checkUpdate(); } });
        // строка: [значок][колонка: заголовок, подпись][шеврон] — подпись нужна, чтобы показывать ход проверки и загрузки
        updSub = (TextView) ((LinearLayout) ((LinearLayout) updRow).getChildAt(1)).getChildAt(1);
        Cards.row(c, more, Icons.LIST, "Список изменений", "Что появилось в каждой версии", Cards.chevron(c), new Runnable() {
            @Override public void run() { host.push(new ChangelogScreen()); }
        });
        final String sig = Util.signatureSha256(c);
        if (!sig.isEmpty()) {
            boolean official = UpdateMath.sameFingerprint(sig, SelfUpdate.RELEASE_SHA256);
            Cards.row(c, more, Icons.SHIELD, "Подпись приложения",
                    "SHA-256 ключа, которым подписан этот APK. Нажмите, чтобы скопировать.\n" + sig
                            + (official ? "\nСовпадает с релизным ключом проекта."
                                        : "\nНЕ совпадает с релизным ключом проекта: это отладочная или чужая сборка, а не релиз автора."),
                    null, new Runnable() {
                        @Override public void run() { Util.copy(ctx, "Подпись Витрины", sig); host.toast("Отпечаток скопирован"); }
                    });
        }
        Cards.row(c, more, Icons.SHIELD, "Лицензия GNU GPL v3", "Текст лицензии", Cards.chevron(c), link("https://www.gnu.org/licenses/gpl-3.0.html"));
        Cards.row(c, more, Icons.SHARE, "OpenStore (mi6e4ka, GPLv3)", "Основа этой версии: протокол запросов и проверка обновлений сделаны по его открытым исходникам. Спасибо автору", Cards.chevron(c),
                link("https://codeberg.org/mi6e4ka/openstore"));
        if (!Support.SOURCE_URL.isEmpty()) {
            Cards.row(c, more, Icons.LIST, "Исходный код Витрины", "Исходники этой версии под GPLv3", Cards.chevron(c), link(Support.SOURCE_URL));
        }
        col.addView(more);
        return root;
    }

    // ---------- обновление Витрины через GitHub ----------

    @Override void onShow() { Installs.add(this); }
    @Override void onHide() { Installs.remove(this); }
    @Override void onDestroy() { alive = false; Installs.remove(this); }

    /** Результат установки самой Витрины (отказ, отмена диалога): показываем в подписи строки. */
    @Override public void onChange(String pkg, Installs.St st) {
        if (!alive || !pkg.equals(ctx.getPackageName())) return;
        if (st.kind == Installs.FAILED) { updBusy = false; setUpd("Не удалось установить: " + st.msg); }
        else if (st.kind == Installs.READY) { updBusy = false; setUpd("Установка отменена. Нажмите, чтобы проверить обновление ещё раз"); }
        else if (st.kind == Installs.INSTALLING && !st.msg.isEmpty()) setUpd(st.msg);
    }

    private void setUpd(String s) { if (updSub != null) updSub.setText(s); }

    private void post(Runnable r) { App.main.post(new Runnable() { @Override public void run() { if (alive) r.run(); } }); }

    private void checkUpdate() {
        if (updBusy) return;
        updBusy = true;
        setUpd("Проверка…");
        final Context app = ctx.getApplicationContext();
        App.io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final SelfUpdate.Release r = SelfUpdate.latest(app);
                    post(new Runnable() { @Override public void run() { updBusy = false; onLatest(r); } });
                } catch (final Throwable t) {
                    post(new Runnable() { @Override public void run() { updBusy = false; setUpd("Не удалось проверить: " + Http.friendly(t)); } });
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
        updBusy = true;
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
                    post(new Runnable() { @Override public void run() { updBusy = false; } });
                } catch (final Throwable t) {
                    post(new Runnable() { @Override public void run() { updBusy = false; setUpd("Не удалось обновить: " + Http.friendly(t)); } });
                }
            }
        });
    }

    private Runnable link(final String url) {
        return new Runnable() {
            @Override public void run() {
                try { ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
                catch (Throwable t) { host.toast("Нет приложения для открытия ссылки"); }
            }
        };
    }
}
