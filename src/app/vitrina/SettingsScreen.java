package app.vitrina;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;

public class SettingsScreen extends Screen {
    private LinearLayout box;
    private UpdateFlow upd;

    @Override View build(Context c) {
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        box = UI.col(c);
        box.setPadding(0, UI.dp(8), 0, UI.dp(32));
        sv.addView(box);
        upd = new UpdateFlow(c, host);
        upd.start();
        render();
        return sv;
    }

    @Override void onShow() { if (box != null) render(); }
    @Override void onDestroy() { if (upd != null) upd.destroy(); }

    private File packagesDir() { return new File(ctx.getCacheDir(), "packages"); }

    private void confirm(String title, String msg, String ok, final Runnable action) {
        new AlertDialog.Builder(ctx).setTitle(title).setMessage(msg)
                .setPositiveButton(ok, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { action.run(); }
                }).setNegativeButton("Отмена", null).show();
    }

    private void render() {
        final Context c = ctx;
        box.removeAllViews();
        box.addView(UI.tv(c, "Настройки", 30, T.text, 2), UI.lp(UI.WRAP, UI.WRAP, 20, 12, 20, 0));

        // ---------- Внешний вид ----------
        box.addView(Cards.group(c, "Внешний вид"));
        LinearLayout look = Cards.card(c);
        final String[] themes = {"Как в системе", "Светлая", "Тёмная"};
        Cards.row(c, look, Icons.CONTRAST, "Тема", null, Cards.value(c, themes[Prefs.theme()]), new Runnable() {
            @Override public void run() {
                new AlertDialog.Builder(ctx).setTitle("Тема")
                        .setSingleChoiceItems(themes, Prefs.theme(), new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) {
                                d.dismiss();
                                if (which != Prefs.theme()) { Prefs.setTheme(which); host.restartTheme(); }
                            }
                        }).show();
            }
        });
        final String[] starts = {"Как в прошлый раз", "Главная", "Обновления", "Настройки"};
        Cards.row(c, look, Icons.HOME, "Вкладка при запуске", null, Cards.value(c, starts[Prefs.startTab() + 1]), new Runnable() {
            @Override public void run() {
                new AlertDialog.Builder(ctx).setTitle("Вкладка при запуске")
                        .setSingleChoiceItems(starts, Prefs.startTab() + 1, new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) { d.dismiss(); Prefs.setStartTab(which - 1); render(); }
                        }).show();
            }
        });
        final String[] uiModes = {"Смартфон", "Телевизор"};
        Cards.row(c, look, Icons.HOME, "Режим интерфейса", "Смартфон — сенсорное управление. Телевизор — пульт, меню слева, крупные элементы",
                Cards.value(c, uiModes[Prefs.isTv() ? 1 : 0]), new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(ctx).setTitle("Режим интерфейса")
                                .setSingleChoiceItems(uiModes, Prefs.isTv() ? 1 : 0, new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) {
                                        d.dismiss();
                                        if (which != (Prefs.isTv() ? 1 : 0)) { Prefs.setDeviceMode(which); App.applyMode(); host.restartTheme(); }
                                    }
                                }).show();
                    }
                });
        final String[] catModes = {"Для смартфона", "Для ТВ: только подходящие", "Для ТВ: все"};
        Cards.row(c, look, Icons.LIST, "Каталог на главной", "«Для ТВ» показывает приложения, которые RuStore помечает как подходящие для телевизора. Быстро переключить можно кнопкой вверху главной и в поиске",
                Cards.value(c, catModes[Prefs.catalogMode()]), new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(ctx).setTitle("Каталог на главной")
                                .setSingleChoiceItems(catModes, Prefs.catalogMode(), new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) {
                                        d.dismiss();
                                        if (which == Prefs.catalogMode()) return;
                                        Prefs.setCatalog(which);
                                        host.catalogChanged();
                                        render();
                                    }
                                }).show();
                    }
                });
        Cards.row(c, look, Icons.HOME, "Полная главная страница", "Выключите, чтобы оставить только поиск: без категорий и полок",
                Cards.toggle(c, Prefs.homeFull(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                        if (on != Prefs.homeFull()) { Prefs.setHomeFull(on); host.restartTheme(); }
                    }
                }), null);
        Cards.row(c, look, Icons.SEARCH, "Поле поиска внизу", "Строка ввода у нижнего края экрана, под большим пальцем. При открытии курсор сразу встаёт в поле",
                Cards.toggle(c, Prefs.searchBottom(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                        if (on != Prefs.searchBottom()) { Prefs.setSearchBottom(on); host.restartTheme(); }
                    }
                }), null);
        if (Prefs.homeFull()) {
            Cards.row(c, look, Icons.LIST, "Полки на главной", "Нейросети, покупки, образование и другие подборки",
                    Cards.value(c, Integer.bitCount(Prefs.shelfMask()) + " из " + HomeScreen.SHELVES.length), new Runnable() {
                        @Override public void run() {
                            final String[] names = new String[HomeScreen.SHELVES.length];
                            final boolean[] on = new boolean[names.length];
                            final int before = Prefs.shelfMask();
                            for (int i = 0; i < names.length; i++) { names[i] = HomeScreen.SHELVES[i][0]; on[i] = (before & (1 << i)) != 0; }
                            new AlertDialog.Builder(ctx).setTitle("Полки на главной")
                                    .setMultiChoiceItems(names, on, new DialogInterface.OnMultiChoiceClickListener() {
                                        @Override public void onClick(DialogInterface d, int which, boolean checked) { on[which] = checked; }
                                    })
                                    .setPositiveButton("Готово", new DialogInterface.OnClickListener() {
                                        @Override public void onClick(DialogInterface d, int w) {
                                            int m = 0;
                                            for (int i = 0; i < on.length; i++) if (on[i]) m |= 1 << i;
                                            if (m != before) { Prefs.setShelfMask(m); host.restartTheme(); }
                                        }
                                    }).setNegativeButton("Отмена", null).show();
                        }
                    });
        }
        addAccent(look);
        Cards.row(c, look, Icons.MOON, "Чёрная тема (AMOLED)", "Чистый чёрный фон в тёмной теме — экономит заряд на OLED-экранах",
                Cards.toggle(c, Prefs.amoled(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                        if (on != Prefs.amoled()) { Prefs.setAmoled(on); host.restartTheme(); }
                    }
                }), null);
        box.addView(look);

        // ---------- Главная ----------
        box.addView(Cards.group(c, "Главная"));
        LinearLayout hm = Cards.card(c);
        Cards.row(c, hm, Icons.HISTORY, "Недавно смотрели", "Полка с последними открытыми приложениями. Если выключить, список не ведётся",
                Cards.toggle(c, Prefs.showRecent(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setShowRecent(on); }
                }), null);
        Cards.row(c, hm, Icons.BOOKMARK, "Избранное на главной", "Полка с сохранёнными приложениями",
                Cards.toggle(c, Prefs.showFavs(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setShowFavs(on); }
                }), null);
        Cards.row(c, hm, Icons.LIST, "Полки в две строки", "Вдвое больше приложений на экране без прокрутки",
                Cards.toggle(c, Prefs.twoRows(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                        if (on != Prefs.twoRows()) { Prefs.setTwoRows(on); host.restartTheme(); }
                    }
                }), null);
        box.addView(hm);

        // ---------- Загрузка и установка ----------
        box.addView(Cards.group(c, "Загрузка и установка"));
        LinearLayout dl = Cards.card(c);
        Cards.row(c, dl, Icons.UPDATE, "Устанавливать после загрузки", "Системное окно подтверждения откроется само. Если выключить — появится кнопка «Установить»",
                Cards.toggle(c, Prefs.autoInstall(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setAutoInstall(on); }
                }), null);
        Cards.row(c, dl, Icons.WIFI, "Только по Wi‑Fi", "Не качать приложения через мобильный интернет и платные сети",
                Cards.toggle(c, Prefs.wifiOnly(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setWifiOnly(on); UpdateJob.schedule(ctx, true); }
                }), null);
        final String[] parLabels = {"1 приложение", "2 приложения", "3 приложения"};
        Cards.row(c, dl, Icons.UPDATE, "Одновременные загрузки", "Сколько приложений скачивается сразу, например при «Обновить все». Изменение действует со следующей загрузки",
                Cards.value(c, parLabels[Prefs.dlParallel() - 1]), new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(ctx).setTitle("Одновременные загрузки")
                                .setSingleChoiceItems(parLabels, Prefs.dlParallel() - 1, new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) { d.dismiss(); Prefs.setDlParallel(which + 1); render(); }
                                }).show();
                    }
                });
        final String[] thrLabels = {"1 поток", "2 потока", "4 потока", "8 потоков"};
        final int[] thrVals = {1, 2, 4, 8};
        int thrIdx = 2;
        for (int i = 0; i < thrVals.length; i++) if (thrVals[i] == Prefs.dlThreads()) thrIdx = i;
        final int thrSel = thrIdx;
        Cards.row(c, dl, Icons.WIFI, "Потоки загрузки", "Сколько соединений использовать при скачивании файла. Больше потоков — быстрее, но сервер может ограничить. Если загрузка обрывается, уменьшите",
                Cards.value(c, thrLabels[thrIdx]), new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(ctx).setTitle("Потоки загрузки")
                                .setSingleChoiceItems(thrLabels, thrSel, new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) { d.dismiss(); Prefs.setDlThreads(thrVals[which]); render(); }
                                }).show();
                    }
                });
        final String[] keepLabels = {"Не хранить", "3 часа", "Сутки", "3 суток", "Неделя"};
        final int[] keepHours = {0, 3, 24, 72, 168};
        int keepIdx = 2;
        for (int i = 0; i < keepHours.length; i++) if (keepHours[i] == Prefs.apkKeepHours()) keepIdx = i;
        final int keepSel = keepIdx;
        Cards.row(c, dl, Icons.LIST, "Хранить скачанные APK", "Если нужная версия уже есть в кеше, повторно она не скачивается",
                Cards.value(c, keepLabels[keepIdx]), new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(ctx).setTitle("Хранить скачанные APK")
                                .setSingleChoiceItems(keepLabels, keepSel, new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) {
                                        d.dismiss();
                                        Prefs.setApkKeepHours(keepHours[which]);
                                        if (keepHours[which] == 0) ApkCache.clear(ctx); else ApkCache.trim(ctx);
                                        render();
                                    }
                                }).show();
                    }
                });
        long apkCacheBytes = ApkCache.size(ctx);
        if (apkCacheBytes > 0) {
            Cards.row(c, dl, Icons.TRASH, "Очистить кеш APK", "Сейчас в кеше: " + Util.size(apkCacheBytes), null, new Runnable() {
                @Override public void run() { ApkCache.clear(ctx); host.toast("Кеш APK очищен"); render(); }
            });
        }
        final String[] pkgLabels = {"Универсальный APK", "По архитектуре (splits)"};
        Cards.row(c, dl, Icons.LIST, "Тип пакета", "Универсальный больше по размеру, но ставится на любые устройства и сохраняется одним .apk. «По архитектуре» экономит трафик, но у части приложений не устанавливается",
                Cards.value(c, pkgLabels[Prefs.pkgMode()]), new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(ctx).setTitle("Тип пакета")
                                .setSingleChoiceItems(pkgLabels, Prefs.pkgMode(), new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) { d.dismiss(); Prefs.setPkgMode(which); render(); }
                                }).show();
                    }
                });
        final String[] splitLabels = {"Одним файлом .apks", "Отдельными .apk"};   // по умолчанию — отдельными .apk
        Cards.row(c, dl, Icons.LIST, "Сохранение в «Загрузки»", "Приложение из одного APK всегда сохраняется как .apk. Если частей несколько (splits), выберите формат",
                Cards.value(c, splitLabels[Prefs.splitSave() == 1 ? 1 : 0]), new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(ctx).setTitle("Приложение из нескольких APK")
                                .setSingleChoiceItems(splitLabels, Prefs.splitSave() == 1 ? 1 : 0, new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) { d.dismiss(); Prefs.setSplitSave(which); render(); }
                                }).show();
                    }
                });
        final String[] modes = {"Сессия (рекомендуется)", "Системный установщик (Intent)", "Root: без подтверждений"};
        final String[] modeShort = {"Session", "Intent", "Root"};
        Cards.row(c, dl, Icons.UPDATE, "Установщик", "Session — обычный режим, Intent — если сессия не работает. Root ставит и обновляет без окна подтверждения (нужен root-доступ)",
                Cards.value(c, modeShort[Prefs.installerMode()]), new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(ctx).setTitle("Установщик")
                                .setSingleChoiceItems(modes, Prefs.installerMode(), new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) {
                                        d.dismiss();
                                        if (which == 2) { askRoot(); return; }
                                        Prefs.setInstallerMode(which);
                                        render();
                                    }
                                }).show();
                    }
                });
        Cards.row(c, dl, Icons.SHIELD, "Установка из этого источника", null,
                Cards.value(c, MainActivity.canInstall(c) ? "Разрешена" : "Не разрешена"), new Runnable() {
                    @Override public void run() {
                        ctx.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.getPackageName())));
                    }
                });
        Cards.row(c, dl, Icons.BELL, "Уведомления", "Прогресс загрузки и запрос подтверждения установки", Cards.chevron(c), new Runnable() {
            @Override public void run() {
                ctx.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.getPackageName()));
            }
        });
        Cards.row(c, dl, Icons.LIST, "Файлы загрузок", "Скачанные и сохранённые APK: установить, отправить или удалить",
                Cards.value(c, filesValue()), new Runnable() {
                    @Override public void run() { host.push(new DownloadsScreen()); }
                });
        box.addView(dl);

        // ---------- Каталог и обновления ----------
        box.addView(Cards.group(c, "Каталог и обновления"));
        LinearLayout cat = Cards.card(c);
        Cards.row(c, cat, Icons.TV, "Каталог", null, Cards.value(c, Prefs.tv() ? "Для ТВ" : "Для телефона"), new Runnable() {
            @Override public void run() {
                new AlertDialog.Builder(ctx).setTitle("Каталог")
                        .setSingleChoiceItems(new String[]{"Приложения для телефона", "Приложения для ТВ"}, Prefs.tv() ? 1 : 0,
                                new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) {
                                        d.dismiss();
                                        if ((which == 1) != Prefs.tv()) { Prefs.setTv(which == 1); host.restartTheme(); }
                                    }
                                }).show();
            }
        });
        final String[] bgLabels = {"Выкл", "Каждые 6 ч", "Каждые 12 ч", "Раз в сутки", "Раз в неделю"};
        final int[] bgHours = {0, 6, 12, 24, 168};
        int bgIdx = 2;
        for (int i = 0; i < bgHours.length; i++) if (bgHours[i] == Prefs.bgHours()) bgIdx = i;
        final int bgSel = bgIdx;
        Cards.row(c, cat, Icons.BELL, "Фоновая проверка", "Уведомление, когда выходят новые версии. Система сама выбирает время запуска, поэтому возможны задержки",
                Cards.value(c, bgLabels[bgIdx]), new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(ctx).setTitle("Фоновая проверка")
                                .setSingleChoiceItems(bgLabels, bgSel, new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) {
                                        d.dismiss();
                                        Prefs.setBgHours(bgHours[which]);
                                        UpdateJob.schedule(ctx, true);
                                        render();
                                    }
                                }).show();
                    }
                });
        Cards.row(c, cat, Icons.REFRESH, "Проверять обновления автоматически", "При запуске и при открытии вкладки «Обновления». Выключено: только по кнопке на вкладке, результат запоминается",
                Cards.toggle(c, Prefs.checkOnStart(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setCheckOnStart(on); }
                }), null);
        final String[] srcNames = {"RuStore / OpenStore / Витрина", "Установлено вручную (пакетный установщик)", "Неизвестно (ADB, Google Play, другое)"};
        int mask = Prefs.updSources();
        int n = Integer.bitCount(mask);
        Cards.row(c, cat, Icons.SEARCH, "Отслеживаемые источники", "Обновления проверяются для приложений из выбранных источников. "
                + "Обновление поверх чужих сборок возможно лишь при той же подписи",
                Cards.value(c, mask == 1 ? "Магазины" : mask == 3 ? "Магазины и вручную" : mask == 7 ? "Все" : n + " из 3"), new Runnable() {
                    @Override public void run() {
                        final boolean[] on = {(Prefs.updSources() & 1) != 0, (Prefs.updSources() & 2) != 0, (Prefs.updSources() & 4) != 0};
                        new AlertDialog.Builder(ctx).setTitle("Отслеживаемые источники")
                                .setMultiChoiceItems(srcNames, on, new DialogInterface.OnMultiChoiceClickListener() {
                                    @Override public void onClick(DialogInterface d, int which, boolean checked) { on[which] = checked; }
                                })
                                .setPositiveButton("Сохранить", new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int w) {
                                        Prefs.setUpdSources((on[0] ? 1 : 0) | (on[1] ? 2 : 0) | (on[2] ? 4 : 0));
                                        Updates.lastScan = 0;
                                        render();
                                    }
                                }).setNegativeButton("Отмена", null).show();
                    }
                });
        int nb = Prefs.blacklist().size();
        Cards.row(c, cat, Icons.CLOSE, "Исключения из проверки", "Чёрный список: приложения, для которых обновления не ищутся и не показываются",
                Cards.value(c, nb == 0 ? "Пусто" : String.valueOf(nb)), new Runnable() {
                    @Override public void run() { host.push(new BlacklistScreen()); }
                });
        box.addView(cat);

        // ---------- Ссылки ----------
        box.addView(Cards.group(c, "Ссылки"));
        LinearLayout lk = Cards.card(c);
        String st = Links.status(c);
        Cards.row(c, lk, Icons.SHARE, "Открывать ссылки RuStore в Витрине",
                Build.VERSION.SDK_INT >= 31
                        ? "Откроются настройки «Открывать по умолчанию»: нажмите «Добавить ссылку» и отметьте rustore.ru, www.rustore.ru и apps.rustore.ru"
                        : "При открытии ссылки rustore.ru выберите Витрину и нажмите «Всегда». Сбросить выбор можно в настройках приложения",
                Cards.value(c, st.isEmpty() ? "Настроить" : st), new Runnable() {
                    @Override public void run() {
                        Uri pkg = Uri.parse("package:" + ctx.getPackageName());
                        try {
                            ctx.startActivity(new Intent(Build.VERSION.SDK_INT >= 31 ? Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS
                                    : Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg));
                        } catch (Throwable t) {
                            ctx.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg));
                        }
                    }
                });
        box.addView(lk);

        // ---------- Поиск и данные ----------
        box.addView(Cards.group(c, "Поиск и данные"));
        LinearLayout data = Cards.card(c);
        Cards.row(c, data, Icons.HISTORY, "Сохранять историю поиска", "Запросы хранятся только на этом устройстве",
                Cards.toggle(c, Prefs.saveHistory(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setSaveHistory(on); }
                }), null);
        Cards.row(c, data, Icons.CLOSE, "Очистить историю поиска", null, Cards.value(c, Prefs.history().size() + " запр."), new Runnable() {
            @Override public void run() { Prefs.clearHistory(); host.toast("История очищена"); render(); }
        });
        final String[] saverLabels = {"Никогда", "В платных сетях", "Всегда"};
        Cards.row(c, data, Icons.WIFI, "Экономия трафика", "Не загружать превью скриншотов: вместо них серые прямоугольники. Нажатие откроет скриншот на весь экран и загрузит его",
                Cards.value(c, saverLabels[Prefs.dataSaver()]), new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(ctx).setTitle("Экономия трафика")
                                .setSingleChoiceItems(saverLabels, Prefs.dataSaver(), new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) { d.dismiss(); Prefs.setDataSaver(which); render(); }
                                }).show();
                    }
                });
        final int[] mbs = {25, 50, 100, 250, 500};
        Cards.row(c, data, Icons.LIST, "Лимит кеша изображений", "Когда кеш превышает лимит, самые давние картинки удаляются сами",
                Cards.value(c, Prefs.imgCacheMb() + " МБ"), new Runnable() {
                    @Override public void run() {
                        String[] names = new String[mbs.length];
                        int sel = 1;
                        for (int i = 0; i < mbs.length; i++) { names[i] = mbs[i] + " МБ"; if (mbs[i] == Prefs.imgCacheMb()) sel = i; }
                        new AlertDialog.Builder(ctx).setTitle("Лимит кеша изображений")
                                .setSingleChoiceItems(names, sel, new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) {
                                        d.dismiss();
                                        Prefs.setImgCacheMb(mbs[which]);
                                        Img.trimAsync();
                                        render();
                                    }
                                }).show();
                    }
                });
        Cards.row(c, data, Icons.TRASH, "Кеш изображений", "Иконки и скриншоты", Cards.value(c, Util.size(Img.cacheSize())), new Runnable() {
            @Override public void run() { Img.clearCache(); host.toast("Кеш очищен"); render(); }
        });
        Cards.row(c, data, Icons.REFRESH, "Сбросить сетевую сессию",
                "Новый идентификатор устройства и подпись запросов. Помогает, если RuStore отклоняет запросы", Cards.chevron(c), new Runnable() {
                    @Override public void run() {
                        confirm("Сбросить сетевую сессию?", "Приложение получит новый идентификатор и подпись при следующем запросе.", "Сбросить", new Runnable() {
                            @Override public void run() {
                                Prefs.sp.edit().remove("sig").remove("device_id").apply();
                                host.toast("Сессия сброшена");
                            }
                        });
                    }
                });
        box.addView(data);

        // ---------- Резервная копия ----------
        box.addView(Cards.group(c, "Резервная копия"));
        LinearLayout bk = Cards.card(c);
        Cards.row(c, bk, Icons.SHARE, "Поделиться копией", "Настройки, избранное, история поиска и пропущенные версии одним текстом. Идентификатор устройства не включается",
                Cards.chevron(c), new Runnable() {
                    @Override public void run() {
                        try {
                            ctx.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, Backup.export()), "Копия Витрины"));
                        } catch (Throwable t) { host.toast("Не удалось создать копию"); }
                    }
                });
        Cards.row(c, bk, Icons.LIST, "Скопировать в буфер обмена", null, Cards.chevron(c), new Runnable() {
            @Override public void run() {
                try { Util.copy(ctx, "Копия Витрины", Backup.export()); host.toast("Копия в буфере обмена"); }
                catch (Throwable t) { host.toast("Не удалось создать копию"); }
            }
        });
        Cards.row(c, bk, Icons.REFRESH, "Восстановить из буфера обмена", "Скопируйте текст копии, затем нажмите сюда. Текущие настройки будут заменены",
                Cards.chevron(c), new Runnable() {
                    @Override public void run() {
                        confirm("Восстановить из копии?", "Настройки, избранное и история из буфера обмена заменят текущие.", "Восстановить", new Runnable() {
                            @Override public void run() {
                                try {
                                    android.content.ClipboardManager cm = (android.content.ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                                    android.content.ClipData cd = cm == null ? null : cm.getPrimaryClip();
                                    CharSequence cs = cd == null || cd.getItemCount() == 0 ? null : cd.getItemAt(0).coerceToText(ctx);
                                    int n = Backup.restore(cs == null ? null : cs.toString());
                                    host.toast("Восстановлено пунктов: " + n);
                                    host.restartTheme();
                                } catch (Throwable t) { host.toast(t.getMessage() == null ? "Не удалось восстановить" : t.getMessage()); }
                            }
                        });
                    }
                });
        box.addView(bk);

        // ---------- Диагностика ----------
        box.addView(Cards.group(c, "Диагностика"));
        LinearLayout dg = Cards.card(c);
        Cards.row(c, dg, Icons.WIFI, "Проверка соединения", "Подпись запросов, доступность каталога, тип сети и VPN", Cards.chevron(c), new Runnable() {
            @Override public void run() {
                final String[] result = {""};
                final android.app.AlertDialog d = new android.app.AlertDialog.Builder(ctx).setTitle("Проверка соединения")
                        .setMessage("Проверяем…").setPositiveButton("Закрыть", null)
                        .setNeutralButton("Скопировать", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface di, int w) { Util.copy(ctx, "Диагностика Витрины", result[0]); host.toast("Скопировано"); }
                        }).create();
                d.show();
                App.io.execute(new Runnable() {
                    @Override public void run() {
                        final String r = Diag.run(ctx);
                        App.main.post(new Runnable() { @Override public void run() { result[0] = r; d.setMessage(r); } });
                    }
                });
            }
        });
        Cards.row(c, dg, Icons.INFO, "Журнал ошибок", "Отчёт о последнем сбое, который можно скопировать и отправить разработчику",
                Cards.value(c, CrashLog.exists(c) ? "Есть" : "Нет"), new Runnable() {
                    @Override public void run() {
                        if (CrashLog.exists(ctx)) CrashLog.showReport(host.activity(), "Журнал ошибок", "Последний сбой приложения.");
                        else host.toast("Сбоев не было");
                    }
                });
        box.addView(dg);

        // ---------- О приложении ----------
        box.addView(Cards.group(c, "О приложении"));
        LinearLayout about = Cards.card(c);
        Cards.row(c, about, Icons.INFO, "О Витрине", null, Cards.value(c, Util.installedVersionName(c, c.getPackageName())), new Runnable() {
            @Override public void run() { host.push(new AboutScreen()); }
        });
        View updRow = Cards.row(c, about, Icons.UPDATE, "Проверить обновление Витрины", upd.status(), Cards.chevron(c),
                new Runnable() { @Override public void run() { upd.check(); } });
        // строка: [значок][колонка: заголовок, подпись][шеврон]; подпись показывает ход проверки и загрузки
        upd.attach((android.widget.TextView) ((LinearLayout) ((LinearLayout) updRow).getChildAt(1)).getChildAt(1));
        Cards.row(c, about, Icons.LIST, "Список изменений", "Что появилось в каждой версии", Cards.chevron(c), new Runnable() {
            @Override public void run() { host.push(new ChangelogScreen()); }
        });
        Cards.row(c, about, Icons.REFRESH, "Сбросить настройки", "Вернуть значения по умолчанию", Cards.chevron(c), new Runnable() {
            @Override public void run() {
                confirm("Сбросить настройки?", "Тема, акцент, загрузка и каталог вернутся к значениям по умолчанию. История поиска останется.", "Сбросить", new Runnable() {
                    @Override public void run() { Prefs.resetSettings(); host.restartTheme(); }
                });
            }
        });
        box.addView(about);

        // ---------- Поддержать Витрину ----------
        if (!Support.DONATE_URL.isEmpty()) {
            box.addView(Cards.group(c, "Поддержать Витрину"));
            LinearLayout thanks = Cards.card(c);
            LinearLayout head = UI.col(c);
            head.setPadding(UI.dp(18), UI.dp(16), UI.dp(18), UI.dp(14));
            LinearLayout top = UI.row(c);
            FrameLayout badge = new FrameLayout(c);
            badge.setBackground(UI.shape(UI.alpha(T.accent, 0.16f), 22));
            badge.addView(UI.icon(c, Icons.HEART, T.accent, 24), new FrameLayout.LayoutParams(UI.dp(24), UI.dp(24), Gravity.CENTER));
            top.addView(badge, new LinearLayout.LayoutParams(UI.dp(44), UI.dp(44)));
            top.addView(UI.tv(c, "Спасибо, что пользуетесь Витриной!", 17, T.text, 2), UI.lp(0, UI.WRAP, 14, 0, 0, 0));
            ((LinearLayout.LayoutParams) top.getChildAt(1).getLayoutParams()).weight = 1;
            head.addView(top);
            TextView msg = UI.tv(c, "Приложение бесплатное, без рекламы и сбора данных. Если оно вам полезно и хочется поблагодарить автора, "
                    + "можно отправить любую сумму через ЮMoney. Это добровольно и ни на что не влияет в работе приложения.", 14, T.text2, 0);
            msg.setLineSpacing(0, 1.15f);
            head.addView(msg, UI.lp(UI.MATCH, UI.WRAP, 0, 12, 0, 0));
            thanks.addView(head);
            Cards.row(c, thanks, Icons.HEART, "Поддержать через ЮMoney", "Откроется страница ЮMoney в браузере", Cards.chevron(c), new Runnable() {
                @Override public void run() {
                    try { ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(Support.DONATE_URL))); }
                    catch (Throwable t) { host.toast("Нет приложения для открытия ссылки"); }
                }
            });
            Cards.row(c, thanks, Icons.SHARE, "Скопировать ссылку", null, null, new Runnable() {
                @Override public void run() { Util.copy(ctx, "Поддержать Витрину", Support.DONATE_URL); host.toast("Ссылка скопирована"); }
            });
            box.addView(thanks);
        }
    }

    /** Режим root включается осознанно: предупреждение и проверка, что root-доступ действительно выдан. */
    private void askRoot() {
        new AlertDialog.Builder(ctx).setTitle("Установка через root")
                .setMessage("Витрина будет устанавливать и обновлять приложения без окна подтверждения, командами pm под su. "
                        + "Включайте, только если понимаете, что это значит. Обновление поверх сборки с другой подписью всё равно не пройдёт.\n\n"
                        + "Нужно выдать Витрине root-доступ (Magisk, KernelSU и т. п.).")
                .setPositiveButton("Включить", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        host.toast("Проверяем root-доступ…");
                        App.io.execute(new Runnable() {
                            @Override public void run() {
                                RootInstaller.forgetCheck();
                                final boolean ok = RootInstaller.available();
                                App.main.post(new Runnable() {
                                    @Override public void run() {
                                        if (ok) { Prefs.setInstallerMode(2); host.toast("Режим root включён"); render(); }
                                        else host.toast("Root-доступ не получен. Разрешите Витрине root в менеджере прав");
                                    }
                                });
                            }
                        });
                    }
                }).setNegativeButton("Отмена", null).show();
    }

    private String filesValue() {
        long n = Util.dirSize(packagesDir()) + DownloadsScreen.savedBytes(ctx);
        return n > 0 ? Util.size(n) : "Пусто";
    }

    private void addAccent(LinearLayout card) {
        final Context c = ctx;
        int cur = Prefs.accent();
        int curColor = T.dark ? T.ACCENT_DARK[cur] : T.ACCENT_LIGHT[cur];
        Cards.row(c, card, Cards.colorTile(c, curColor), "Акцентный цвет", T.ACCENT_NAMES[cur], null, null);
        LinearLayout row = UI.row(c);
        row.setPadding(UI.dp(12), 0, UI.dp(12), UI.dp(14));
        for (int i = 0; i < T.ACCENT_LIGHT.length; i++) {
            final int idx = i;
            FrameLayout cell = new FrameLayout(c);
            FrameLayout dot = new FrameLayout(c);
            dot.setBackground(UI.shape(T.dark ? T.ACCENT_DARK[i] : T.ACCENT_LIGHT[i], 18));
            if (i == cur) {
                dot.addView(UI.icon(c, Icons.CHECK, T.dark ? 0xFF10131F : 0xFFFFFFFF, 20),
                        new FrameLayout.LayoutParams(UI.dp(20), UI.dp(20), Gravity.CENTER));
            }
            cell.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { if (Prefs.accent() != idx) { Prefs.setAccent(idx); host.restartTheme(); } }
            });
            cell.addView(dot, new FrameLayout.LayoutParams(UI.dp(36), UI.dp(36), Gravity.CENTER));
            row.addView(cell, new LinearLayout.LayoutParams(0, UI.dp(44), 1f));   // шесть цветов делят ширину поровну
        }
        card.addView(row);
    }
}
