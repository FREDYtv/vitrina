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
    private ScrollView sv;
    private UpdateFlow upd;
    /** Раскрыт ли блок «Дополнительно» в разделе загрузки. Состояние живёт, пока открыт экран. */
    private boolean showAdvanced;
    /** Позиция прокрутки, которую надо вернуть после пересоздания экрана (смена темы, акцента, режима и т. п.). */
    private static int pendingScroll = -1;

    @Override View build(Context c) {
        sv = new ScrollView(c);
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
    @Override void onDestroy() {
        if (sv != null) pendingScroll = sv.getScrollY();   // после recreate() вернёмся на то же место
        if (upd != null) upd.destroy();
    }

    private File packagesDir() { return new File(ctx.getCacheDir(), "packages"); }

    private void confirm(String title, String msg, String ok, final Runnable action) {
        new AlertDialog.Builder(ctx).setTitle(title).setMessage(msg)
                .setPositiveButton(ok, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { action.run(); }
                }).setNegativeButton("Отмена", null).show();
    }

    // значения из старой или отредактированной копии настроек не должны ронять индексацию массивов
    private static int themeIdx() { int t = Prefs.theme(); return t < 0 || t > 2 ? 0 : t; }
    private static int accentIdx() { int a = Prefs.accent(); return a < 0 || a >= T.ACCENT_NAMES.length ? 0 : a; }

    private void render() {
        final Context c = ctx;
        // Не сбрасывать прокрутку вверх: после разворота «Дополнительно» и любых изменений остаёмся на том же месте
        final int keepY = pendingScroll >= 0 ? pendingScroll : (sv != null ? sv.getScrollY() : 0);
        pendingScroll = -1;
        box.removeAllViews();
        box.addView(UI.tv(c, "Настройки", 30, T.text, 2), UI.lp(UI.WRAP, UI.WRAP, 20, 12, 20, 20));

        // ---------- Внешний вид ----------
        box.addView(Cards.group(c, "Внешний вид"));
        LinearLayout look = Cards.card(c);
        final String[] themes = {"Как в системе", "Светлая", "Тёмная"};
        Cards.row(c, look, Icons.CONTRAST, "Тема", null, Cards.value(c, themes[themeIdx()]), new Runnable() {
            @Override public void run() {
                new AlertDialog.Builder(ctx).setTitle("Тема")
                        .setSingleChoiceItems(themes, themeIdx(), new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) {
                                d.dismiss();
                                if (which != Prefs.theme()) { Prefs.setTheme(which); host.restartTheme(); }
                            }
                        }).show();
            }
        });
        final String[] styleNames = T.STYLE_NAMES;
        Cards.row(c, look, Icons.SETTINGS, "Стиль", "Оформление: современное или ретро в духе Android 4",
                Cards.value(c, styleNames[Prefs.style() == 1 ? 1 : 0]), new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(ctx).setTitle("Стиль")
                                .setSingleChoiceItems(styleNames, Prefs.style() == 1 ? 1 : 0, new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) {
                                        d.dismiss();
                                        if (which != Prefs.style()) { Prefs.setStyle(which); host.restartTheme(); }
                                    }
                                }).show();
                    }
                });
        if (!T.retro) addAccent(look);   // в ретро-стиле цвет фиксированный — фирменный синий Android 4
        final String[] uiModes = {"Смартфон", "Телевизор"};
        Cards.row(c, look, Icons.HOME, "Режим интерфейса", "Пульт и крупные элементы для ТВ",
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
        if (!T.retro) Cards.row(c, look, Icons.MOON, "Чёрная тема (AMOLED)", "Чистый чёрный фон на OLED-экранах",
                Cards.toggle(c, Prefs.amoled(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                        if (on != Prefs.amoled()) { Prefs.setAmoled(on); host.restartTheme(); }
                    }
                }), null);
        final String[] starts = {"Как в прошлый раз", "Главная", "Обновления", "Настройки"};
        Cards.row(c, look, Icons.HOME, "Вкладка при запуске", null,
                Cards.value(c, starts[Prefs.startTab() + 1]), new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(ctx).setTitle("Вкладка при запуске")
                                .setSingleChoiceItems(starts, Prefs.startTab() + 1, new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) { d.dismiss(); Prefs.setStartTab(which - 1); render(); }
                                }).show();
                    }
                });
        Cards.row(c, look, Icons.HOME, "Полная главная страница", "Категории и полки. Выключите, чтобы оставить только поиск",
                Cards.toggle(c, Prefs.homeFull(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                        if (on != Prefs.homeFull()) { Prefs.setHomeFull(on); host.restartTheme(); }
                    }
                }), null);
        Cards.row(c, look, Icons.SEARCH, "Поле поиска внизу", "Строка ввода у нижнего края экрана, под большим пальцем",
                Cards.toggle(c, Prefs.searchBottom(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                        if (on != Prefs.searchBottom()) { Prefs.setSearchBottom(on); host.restartTheme(); }
                    }
                }), null);
        box.addView(look);

        // ---------- Быстрый режим (для всей Витрины, не только загрузки) ----------
        box.addView(Cards.group(c, "Быстрый режим"));
        LinearLayout perf = Cards.card(c);
        Cards.row(c, perf, Icons.UPDATE, "Быстрый режим",
                "Меньше анимаций, фоновых запросов и карточек в полках — для старых устройств и ТВ-приставок",
                Cards.toggle(c, Prefs.fast(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                        if (on == Prefs.fast()) return;
                        Prefs.setFast(on);
                        App.applyFastMode();      // размер пула потоков меняется сразу, без перезапуска
                        host.toast(on ? "Быстрый режим включён" : "Быстрый режим выключен");
                    }
                }), null);
        if (android.os.Build.VERSION.SDK_INT < 21) {
            Cards.row(c, perf, Icons.UPDATE, "Оптимизировать Витрину",
                    "Быстрый режим, ретро-стиль, один поток загрузки и очистка кеша картинок одним нажатием",
                    Cards.chevron(c), new Runnable() {
                        @Override public void run() {
                            Prefs.setFast(true);
                            App.applyFastMode();
                            Prefs.setStyle(1);
                            Prefs.setDlThreads(1);
                            Img.clearCache();
                            host.toast("Готово: включены быстрый режим и ретро-стиль");
                            host.restartTheme();
                        }
                    });
        }
        box.addView(perf);

        // ---------- Главная страница ----------
        if (Prefs.homeFull()) {
            box.addView(Cards.group(c, "Главная страница"));
            LinearLayout hm = Cards.card(c);
            Cards.row(c, hm, Icons.UPDATE, "Подборка дня", "Темы и приложения меняются каждый день и по кнопке обновления",
                    Cards.toggle(c, Prefs.homeDaily(), new CompoundButton.OnCheckedChangeListener() {
                        @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                            if (on != Prefs.homeDaily()) { Prefs.setHomeDaily(on); host.catalogChanged(); }
                        }
                    }), null);
            Cards.row(c, hm, Icons.LIST, "Полки на главной", "Какие подборки показывать",
                    Cards.value(c, Integer.bitCount(Prefs.shelfMask() & ((1 << HomeScreen.SHELVES.length) - 1)) + " из " + HomeScreen.SHELVES.length), new Runnable() {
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
            Cards.row(c, hm, Icons.LIST, "Полки в две строки", "Больше приложений на экране без прокрутки",
                    Cards.toggle(c, Prefs.twoRows(), new CompoundButton.OnCheckedChangeListener() {
                        @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                            if (on != Prefs.twoRows()) { Prefs.setTwoRows(on); host.restartTheme(); }
                        }
                    }), null);
            Cards.row(c, hm, Icons.HISTORY, "Недавно смотрели", "Полка последних открытых приложений",
                    Cards.toggle(c, Prefs.showRecent(), new CompoundButton.OnCheckedChangeListener() {
                        @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setShowRecent(on); }
                    }), null);
            Cards.row(c, hm, Icons.BOOKMARK, "Избранное на главной", "Полка сохранённых приложений",
                    Cards.toggle(c, Prefs.showFavs(), new CompoundButton.OnCheckedChangeListener() {
                        @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setShowFavs(on); }
                    }), null);
            box.addView(hm);
        }

        // ---------- Загрузка и установка ----------
        box.addView(Cards.group(c, "Загрузка и установка"));
        LinearLayout dl = Cards.card(c);
        Cards.row(c, dl, Icons.UPDATE, "Устанавливать после загрузки", "Системное окно подтверждения откроется само",
                Cards.toggle(c, Prefs.autoInstall(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setAutoInstall(on); }
                }), null);
        Cards.row(c, dl, Icons.WIFI, "Только по Wi‑Fi", "Не скачивать через мобильный интернет",
                Cards.toggle(c, Prefs.wifiOnly(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setWifiOnly(on); scheduleJob(); }
                }), null);
        Cards.row(c, dl, Icons.LIST, "Файлы загрузок", "Скачанные и сохранённые APK",
                Cards.value(c, filesValue()), new Runnable() {
                    @Override public void run() { host.push(new DownloadsScreen()); }
                });
        final String[] keepLabels = {"Не хранить", "3 часа", "Сутки", "3 суток", "Неделя"};
        final int[] keepHours = {0, 3, 24, 72, 168};
        int keepIdx = 2;
        for (int i = 0; i < keepHours.length; i++) if (keepHours[i] == Prefs.apkKeepHours()) keepIdx = i;
        final int keepSel = keepIdx;
        Cards.row(c, dl, Icons.LIST, "Хранить скачанные APK", "Уже скачанное не загружается повторно",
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
        // Редко нужные настройки — под сворачиваемым пунктом, чтобы не перегружать экран
        final Runnable toggleAdvanced = new Runnable() {
            @Override public void run() {
                showAdvanced = !showAdvanced;
                render();
            }
        };
        Cards.row(c, dl, Icons.SETTINGS, "Дополнительно",
                showAdvanced ? "Развёрнуто — нажмите, чтобы свернуть" : "Тип пакета, установщик, потоки, одновременные загрузки",
                UI.icon(c, Icons.CHEV_D, showAdvanced ? T.accent : T.text2, 20), toggleAdvanced);
        if (showAdvanced) {
            final String[] parLabels = {"1 приложение", "2 приложения", "3 приложения"};
            Cards.row(c, dl, Icons.UPDATE, "Одновременные загрузки", "Сколько приложений скачивается сразу",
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
            Cards.row(c, dl, Icons.WIFI, "Потоки загрузки", "Соединений на один файл: больше — быстрее",
                    Cards.value(c, thrLabels[thrIdx]), new Runnable() {
                        @Override public void run() {
                            new AlertDialog.Builder(ctx).setTitle("Потоки загрузки")
                                    .setSingleChoiceItems(thrLabels, thrSel, new DialogInterface.OnClickListener() {
                                        @Override public void onClick(DialogInterface d, int which) { d.dismiss(); Prefs.setDlThreads(thrVals[which]); render(); }
                                    }).show();
                        }
                    });
            final String[] pkgLabels = {"Универсальный APK", "По архитектуре (splits)"};
            Cards.row(c, dl, Icons.LIST, "Тип пакета", "Универсальный APK или части под устройство",
                    Cards.value(c, pkgLabels[Prefs.pkgMode()]), new Runnable() {
                        @Override public void run() {
                            if (android.os.Build.VERSION.SDK_INT < 21) { host.toast("Наборы APK (splits) поддерживаются с Android 5.0"); return; }
                            new AlertDialog.Builder(ctx).setTitle("Тип пакета")
                                    .setSingleChoiceItems(pkgLabels, Prefs.pkgMode(), new DialogInterface.OnClickListener() {
                                        @Override public void onClick(DialogInterface d, int which) { d.dismiss(); Prefs.setPkgMode(which); render(); }
                                    }).show();
                        }
                    });
            final String[] splitLabels = {"Одним файлом .apks", "Отдельными .apk"};   // по умолчанию — отдельными .apk
            Cards.row(c, dl, Icons.LIST, "Сохранение в «Загрузки»", "Формат для приложений из нескольких APK",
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
            Cards.row(c, dl, Icons.UPDATE, "Установщик", "Session — обычный режим, Intent — если сессия не работает, Root — без окна подтверждения",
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
            Cards.row(c, dl, Icons.CHEV_D, "Свернуть дополнительные настройки", null, null, toggleAdvanced);
        }
        box.addView(dl);

        // ---------- Каталог и обновления ----------
        box.addView(Cards.group(c, "Каталог и обновления"));
        LinearLayout cat = Cards.card(c);
        Cards.row(c, cat, Icons.TV, "Каталог", "Что отдаёт RuStore: приложения для телефона или для ТВ",
                Cards.value(c, Prefs.tv() ? "Для ТВ" : "Для телефона"), new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(ctx).setTitle("Каталог")
                                .setSingleChoiceItems(new String[]{"Приложения для телефона", "Приложения для ТВ"}, Prefs.tv() ? 1 : 0,
                                        new DialogInterface.OnClickListener() {
                                            @Override public void onClick(DialogInterface d, int which) {
                                                d.dismiss();
                                                if ((which == 1) != Prefs.tv()) { Prefs.setTv(which == 1); host.catalogChanged(); render(); }
                                            }
                                        }).show();
                    }
                });
        Cards.row(c, cat, Icons.REFRESH, "Проверять обновления автоматически", "При запуске и при открытии вкладки «Обновления»",
                Cards.toggle(c, Prefs.checkOnStart(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setCheckOnStart(on); }
                }), null);
        final String[] bgLabels = {"Выкл", "Каждые 6 ч", "Каждые 12 ч", "Раз в сутки", "Раз в неделю"};
        final int[] bgHours = {0, 6, 12, 24, 168};
        int bgIdx = 2;
        for (int i = 0; i < bgHours.length; i++) if (bgHours[i] == Prefs.bgHours()) bgIdx = i;
        final int bgSel = bgIdx;
        Cards.row(c, cat, Icons.BELL, "Фоновая проверка", "Уведомление, когда выходят новые версии",
                Cards.value(c, bgLabels[bgIdx]), new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(ctx).setTitle("Фоновая проверка")
                                .setSingleChoiceItems(bgLabels, bgSel, new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) {
                                        d.dismiss();
                                        Prefs.setBgHours(bgHours[which]);
                                        scheduleJob();
                                        render();
                                    }
                                }).show();
                    }
                });
        final String[] srcNames = {"RuStore / OpenStore / Витрина", "Установлено вручную (пакетный установщик)", "Неизвестно (ADB, Google Play, другое)"};
        int mask = Prefs.updSources();
        int n = Integer.bitCount(mask);
        Cards.row(c, cat, Icons.SEARCH, "Отслеживаемые источники", "Откуда установлены проверяемые приложения. "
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
                                        Updates.lastScan = 0;                    // следующий просмотр «Обновлений» сверит заново
                                        if (Prefs.checkOnStart()) Updates.scanIfStale(ctx);
                                        else host.toast("Список обновлений обновится при следующей проверке");
                                        render();
                                    }
                                }).setNegativeButton("Отмена", null).show();
                    }
                });
        int nb = Prefs.blacklist().size();
        Cards.row(c, cat, Icons.CLOSE, "Исключения из проверки", "Приложения, для которых обновления не ищутся",
                Cards.value(c, nb == 0 ? "Пусто" : String.valueOf(nb)), new Runnable() {
                    @Override public void run() { host.push(new BlacklistScreen()); }
                });
        box.addView(cat);

        // ---------- Поиск и память ----------
        box.addView(Cards.group(c, "Поиск и память"));
        LinearLayout data = Cards.card(c);
        Cards.row(c, data, Icons.HISTORY, "Сохранять историю поиска", "Запросы хранятся только на этом устройстве",
                Cards.toggle(c, Prefs.saveHistory(), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean on) { Prefs.setSaveHistory(on); }
                }), null);
        Cards.row(c, data, Icons.CLOSE, "Очистить историю поиска", null, Cards.value(c, Prefs.history().size() + " запр."), new Runnable() {
            @Override public void run() { Prefs.clearHistory(); host.toast("История очищена"); render(); }
        });
        final String[] saverLabels = {"Никогда", "В платных сетях", "Всегда"};
        Cards.row(c, data, Icons.WIFI, "Экономия трафика", "Не загружать превью скриншотов — вместо них серые прямоугольники",
                Cards.value(c, saverLabels[Prefs.dataSaver()]), new Runnable() {
                    @Override public void run() {
                        new AlertDialog.Builder(ctx).setTitle("Экономия трафика")
                                .setSingleChoiceItems(saverLabels, Prefs.dataSaver(), new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int which) { d.dismiss(); Prefs.setDataSaver(which); render(); }
                                }).show();
                    }
                });
        final int[] mbs = {25, 50, 100, 250, 500};
        Cards.row(c, data, Icons.LIST, "Лимит кеша изображений", "Самые давние картинки удаляются сами",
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
        long apkCacheBytes = ApkCache.size(ctx);
        if (apkCacheBytes > 0) {
            Cards.row(c, data, Icons.TRASH, "Очистить кеш APK", "Сейчас в кеше: " + Util.size(apkCacheBytes), null, new Runnable() {
                @Override public void run() { ApkCache.clear(ctx); host.toast("Кеш APK очищен"); render(); }
            });
        }
        box.addView(data);

        // ---------- Безопасность ----------
        box.addView(Cards.group(c, "Безопасность"));
        LinearLayout sec = Cards.card(c);
        Cards.row(c, sec, Icons.SHIELD, "Безопасность Витрины", "Откуда берутся приложения, как проверяются файлы, почему антивирус может ругаться",
                Cards.chevron(c), new Runnable() {
                    @Override public void run() { host.push(new SecurityScreen()); }
                });
        Cards.row(c, sec, Icons.SHIELD, "Установка из этого источника", "Системное разрешение для установки APK",
                Cards.value(c, MainActivity.canInstall(c) ? "Разрешена" : "Не разрешена"), new Runnable() {
                    @Override public void run() {
                        ctx.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.getPackageName())));
                    }
                });
        Cards.row(c, sec, Icons.BELL, "Уведомления", "Прогресс загрузки и запрос подтверждения установки", Cards.chevron(c), new Runnable() {
            @Override public void run() {
                ctx.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.getPackageName()));
            }
        });
        box.addView(sec);

        // ---------- Резервная копия ----------
        box.addView(Cards.group(c, "Резервная копия"));
        LinearLayout bk = Cards.card(c);
        Cards.row(c, bk, Icons.SHARE, "Поделиться копией", "Настройки, избранное и история одним текстом. Идентификатор устройства не включается",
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
        Cards.row(c, bk, Icons.REFRESH, "Восстановить из буфера обмена", "Заменит текущие настройки", Cards.chevron(c), new Runnable() {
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
        Cards.row(c, dg, Icons.WIFI, "Проверка соединения", "Подпись запросов, доступ к каталогу, сеть и VPN", Cards.chevron(c), new Runnable() {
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
        Cards.row(c, dg, Icons.INFO, "Журнал ошибок", "Отчёт о последнем сбое для разработчика",
                Cards.value(c, CrashLog.exists(c) ? "Есть" : "Нет"), new Runnable() {
                    @Override public void run() {
                        if (CrashLog.exists(ctx)) CrashLog.showReport(host.activity(), "Журнал ошибок", "Последний сбой приложения.");
                        else host.toast("Сбоев не было");
                    }
                });
        Cards.row(c, dg, Icons.REFRESH, "Сбросить сетевую сессию", "Новый идентификатор устройства и подпись запросов", Cards.chevron(c), new Runnable() {
            @Override public void run() {
                confirm("Сбросить сетевую сессию?", "Приложение получит новый идентификатор и подпись при следующем запросе.", "Сбросить", new Runnable() {
                    @Override public void run() {
                        Prefs.sp.edit().remove("sig").remove("device_id").apply();
                        host.toast("Сессия сброшена");
                    }
                });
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
                confirm("Сбросить настройки?", "Тема, акцент, обновления, загрузка, каталог и настройки главной вернутся к значениям по умолчанию. "
                        + "История поиска, избранное и исключения останутся.", "Сбросить", new Runnable() {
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
        if (keepY > 0) sv.post(new Runnable() {
            @Override public void run() { sv.scrollTo(0, keepY); }
        });
    }

    /** Периодическая проверка в фоне: JobScheduler с Android 5.0, на Android 4.x — AlarmManager. */
    private void scheduleJob() {
        if (android.os.Build.VERSION.SDK_INT >= 21) UpdateJob.schedule(ctx, true);
        else UpdateAlarm.schedule(ctx);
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
        int cur = accentIdx();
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
