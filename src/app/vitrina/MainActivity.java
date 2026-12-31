package app.vitrina;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;

public class MainActivity extends Activity implements Host {
    private FrameLayout content, overlay;
    private LinearLayout nav;
    private View navWrap;
    private boolean railMode;
    private ModeChooser chooser;
    private final Screen[] tabs = new Screen[3];
    private final View[] tabViews = new View[3];
    private final ArrayList<Screen> stack = new ArrayList<>();
    private final ArrayList<View> stackViews = new ArrayList<>();
    private View[] navItems = new View[3];
    private TextView badge;
    private int cur = -1;
    private boolean darkAtCreate;

    @Override protected void onCreate(Bundle b) {
        T.apply(this);
        darkAtCreate = T.dark;
        setTheme(T.dark ? R.style.Dark : R.style.Light);
        super.onCreate(b);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(T.bg));
        if (Build.VERSION.SDK_INT >= 21) {        // setStatusBarColor/setNavigationBarColor появились в Android 5.0
            getWindow().setStatusBarColor(T.bg);
            getWindow().setNavigationBarColor(T.surface);
        }
        if (Build.VERSION.SDK_INT >= 23) {       // тёмные значки строки состояния (API 23) и навигации (API 26)
            int flags = 0;
            if (!T.dark) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }

        railMode = Prefs.isTv() || getResources().getConfiguration().smallestScreenWidthDp >= 600;   // планшет и ТВ: навигация слева
        LinearLayout root = railMode ? UI.row(this) : UI.col(this);
        root.setBackgroundColor(T.bg);
        FrameLayout stage = new FrameLayout(this);
        content = new FrameLayout(this);
        overlay = new FrameLayout(this);
        stage.addView(content, new FrameLayout.LayoutParams(-1, -1));
        stage.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        if (railMode) {
            root.addView(buildNav(), new LinearLayout.LayoutParams(-2, -1));   // на всю высоту, ширина по содержимому
            root.addView(stage, new LinearLayout.LayoutParams(0, -1, 1f));
        } else {
            root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1f));
            root.addView(buildNav());
        }
        setContentView(root);
        if (Prefs.isTv()) Tv.install(this, content, overlay, nav, stackViews);        // пульт: фокус и рамка у всех кнопок

        Updates.restore(this);     // результаты прошлой проверки (список обновлений) не пропадают при перезапуске
        Updates.listener = new Runnable() {
            @Override public void run() {
                setBadge(Updates.updates.size());
                if (tabs[1] != null) tabs[1].onUpdatesChanged();
            }
        };
        int startTab = Prefs.startTab() >= 0 && Prefs.startTab() < 3 ? Prefs.startTab() : Prefs.lastTab();
        selectTab(startTab >= 0 && startTab < 3 ? startTab : 0);
        setBadge(Updates.updates.size());
        if (Prefs.deviceMode() == -1) showModeChooser();            // первый запуск: смартфон или телевизор?
        if (Prefs.checkOnStart()) {
            App.main.postDelayed(new Runnable() {
                @Override public void run() { Updates.scanIfStale(MainActivity.this); }
            }, 1500);
        }

        if (Build.VERSION.SDK_INT >= 33 && Prefs.deviceMode() != -1 && !Prefs.sp.getBoolean("asked_notif", false)) {
            Prefs.sp.edit().putBoolean("asked_notif", true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        if (b == null) handleIntent(getIntent());   // при перезапуске из-за темы ссылку второй раз не открываем
        if (Build.VERSION.SDK_INT >= 21) UpdateJob.schedule(this, false);   // JobScheduler есть с Android 5.0
        else UpdateAlarm.schedule(this);                                     // на Android 4.x — AlarmManager
        App.main.postDelayed(new Runnable() {
            @Override public void run() { if (!isFinishing()) { if (CrashLog.exists(MainActivity.this)) CrashLog.askIfAny(MainActivity.this); else if (Prefs.deviceMode() != -1) showWhatsNew(); } }
        }, 600);
    }

    /** После обновления показываем короткое окно с изменениями последней версии. */
    private void showWhatsNew() {
        if (isFinishing()) return;
        String ver = Util.installedVersionName(this, getPackageName());
        String seen = Prefs.lastSeenVersion();
        if (ver.equals(seen)) return;
        boolean upgraded = !seen.isEmpty() || Prefs.sp.contains("device_id");   // не показываем при самой первой установке
        Prefs.setLastSeenVersion(ver);
        if (!upgraded || Changelog.ALL.length == 0 || !Changelog.ALL[0].version.equals(ver)) return;
        Changelog.Entry e = Changelog.ALL[0];
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(ChangelogScreen.bodyView(this, e));
        new AlertDialog.Builder(this).setTitle("Что нового в " + e.version).setView(sv)
                .setPositiveButton("Отлично", null)
                .setNeutralButton("Все изменения", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) { push(new ChangelogScreen()); }
                }).show();
    }

    private View buildNav() {
        nav = railMode ? UI.col(this) : UI.row(this);
        nav.setBackgroundColor(T.surface);
        if (railMode) { nav.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL); nav.setPadding(0, UI.dp(20), 0, UI.dp(8)); }
        else nav.setPadding(0, UI.dp(6), 0, UI.dp(6));
        String[] names = {Prefs.homeFull() ? "Главная" : "Поиск", "Обновления", "Настройки"};
        int[] icons = {Prefs.homeFull() ? Icons.HOME : Icons.SEARCH, Icons.UPDATE, Icons.SETTINGS};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout item = UI.col(this);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setTag(new Object[]{icons[i], names[i]});
            UI.press(item, 0x00000000, 0);
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { if (!stack.isEmpty()) closeAll(); selectTab(idx); }
            });
            if (railMode) {
                item.setPadding(0, UI.dp(8), 0, UI.dp(8));
                nav.addView(item, new LinearLayout.LayoutParams(-1, UI.WRAP));
            } else {
                nav.addView(item, UI.weight(UI.WRAP, 1));
            }
            navItems[i] = item;
        }
        if (railMode) {
            LinearLayout rail = UI.row(this);
            rail.addView(nav, new LinearLayout.LayoutParams(UI.dp(88), -1));
            View vline = new View(this);
            vline.setBackgroundColor(T.outline);
            rail.addView(vline, new LinearLayout.LayoutParams(Math.max(1, UI.dp(1) / 2 + 1), -1));
            navWrap = rail;
            return rail;
        }
        View line = UI.divider(this);
        LinearLayout wrap = UI.col(this);
        wrap.addView(line);
        wrap.addView(nav);
        navWrap = wrap;
        return wrap;
    }

    private void paintNav() {
        for (int i = 0; i < 3; i++) {
            LinearLayout item = (LinearLayout) navItems[i];
            Object[] t = (Object[]) item.getTag();
            boolean sel = i == cur;
            item.removeAllViews();
            FrameLayout pill = new FrameLayout(this);
            pill.setBackground(UI.shape(sel ? T.accentSoft : 0x00000000, 12));
            pill.addView(UI.icon(this, (Integer) t[0], sel ? T.accent : T.text2, 24),
                    new FrameLayout.LayoutParams(UI.dp(24), UI.dp(24), Gravity.CENTER));
            item.addView(pill, new LinearLayout.LayoutParams(UI.dp(60), UI.dp(32)));
            item.addView(UI.tv(this, (String) t[1], 11.5f, sel ? T.accent : T.text2, sel ? 2 : 1), UI.lp(UI.WRAP, UI.WRAP, 0, 3, 0, 0));
            if (i == 1 && Updates.updates.size() > 0) {
                TextView bd = UI.tv(this, String.valueOf(Updates.updates.size()), 10, 0xFFFFFFFF, 2);
                bd.setGravity(Gravity.CENTER);
                bd.setBackground(UI.shape(0xFFE53935, 8));
                bd.setPadding(UI.dp(4), 0, UI.dp(4), 0);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(UI.WRAP, UI.dp(16), Gravity.TOP | Gravity.END);
                lp.setMargins(0, UI.dp(1), UI.dp(10), 0);
                pill.addView(bd, lp);
                bd.setMinWidth(UI.dp(16));
            }
        }
    }

    private Screen makeTab(int i) {
        if (i == 0) return Prefs.homeFull() ? new HomeScreen() : new SearchScreen("", true);
        if (i == 1) return new UpdatesScreen();
        return new SettingsScreen();
    }

    private void selectTab(int i) {
        if (cur == i) return;
        if (cur >= 0 && tabs[cur] != null) { tabs[cur].onHide(); content.removeAllViews(); }
        cur = i;
        Prefs.setLastTab(i);
        if (tabs[i] == null) {
            tabs[i] = makeTab(i);
            tabs[i].host = this;
            tabs[i].ctx = this;
            View built = tabs[i].build(this);
            tabs[i].view = built;
            tabViews[i] = new Centered(this, built, tabs[i].maxWidthDp());
        }
        content.addView(tabViews[i], new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER_HORIZONTAL));
        paintNav();
        tabs[i].onShow();
    }

    /** На планшете боковая панель остаётся видимой всегда. */
    private void setNavVisible(boolean v) {
        if (railMode || navWrap == null) return;
        navWrap.setVisibility(v ? View.VISIBLE : View.GONE);
    }

    private void closeAll() {
        while (!stack.isEmpty()) {
            Screen s = stack.remove(stack.size() - 1);
            View v = stackViews.remove(stackViews.size() - 1);
            s.onHide(); s.onDestroy();
            overlay.removeView(v);
        }
        nav.setVisibility(View.VISIBLE);
        setNavVisible(true);
        if (Prefs.isTv()) content.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);   // без этого пульт больше не попадает в содержимое
        Screen t = top();                      // вкладка под закрытыми страницами снова на экране: возвращаем ей onShow (слушатели, полки)
        if (t != null) t.onShow();
    }

    @Override public void push(Screen s) {
        Screen below = top();
        if (below != null) below.onHide();
        s.host = this;
        s.ctx = this;
        View v = s.build(this);
        s.view = v;
        FrameLayout w = new FrameLayout(this);
        w.setBackgroundColor(T.bg);
        w.setClickable(true);
        w.addView(new Centered(this, v, s.maxWidthDp()), new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER_HORIZONTAL));
        overlay.addView(w, new FrameLayout.LayoutParams(-1, -1));
        stack.add(s);
        stackViews.add(w);
        if (Prefs.isTv()) {                                // пульт: экран под открытым не должен принимать фокус
            content.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            Tv.focusTop();
        }
        setNavVisible(false);
        if (Prefs.fast()) {
            w.setAlpha(1f);                                // быстрый режим: без анимации перехода
        } else {
            w.setAlpha(0f);
            w.setTranslationX(UI.dp(36));
            w.animate().alpha(1f).translationX(0).setDuration(180).start();
        }
        s.onShow();
    }

    @Override public void home() {
        Util.hideKeyboard(overlay);
        if (!stack.isEmpty()) closeAll();
        selectTab(0);
    }

    @Override public int depth() { return stack.size() + 1; }

    @Override public void pop() {
        if (stack.isEmpty()) return;
        final Screen s = stack.remove(stack.size() - 1);
        final View w = stackViews.remove(stackViews.size() - 1);
        Util.hideKeyboard(w);
        s.onHide();
        if (Prefs.fast()) {
            overlay.removeView(w);
            s.onDestroy();
        } else {
            w.animate().alpha(0f).translationX(UI.dp(36)).setDuration(150).withEndAction(new Runnable() {
                @Override public void run() { overlay.removeView(w); s.onDestroy(); }
            }).start();
        }
        if (stack.isEmpty()) {
            setNavVisible(true);
            if (Prefs.isTv()) content.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        }
        Screen t = top();
        if (t != null) t.onShow();
    }

    private Screen top() {
        if (!stack.isEmpty()) return stack.get(stack.size() - 1);
        return cur >= 0 ? tabs[cur] : null;
    }

    @Override public void openApp(Models.Brief preview, String pkg) { push(new DetailScreen(pkg, preview)); }
    @Override public void openSearch(String q) { push(new SearchScreen(q)); }
    @Override public void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    @Override public Activity activity() { return this; }

    @Override public void restartTheme() { recreate(); }

    @Override public void catalogChanged() {
        Screen old = tabs[0];
        if (old instanceof SearchScreen) {
            old.onCatalogChanged();           // вкладка «Поиск»: остаёмся на экране, запрос и результаты сохраняются
        } else {
            if (old != null) { old.onHide(); old.onDestroy(); tabs[0] = null; tabViews[0] = null; }
            if (cur == 0) {
                content.removeAllViews();
                cur = -1;                     // selectTab пропускает «ту же» вкладку: сбрасываем, чтобы собрать главную заново
                selectTab(0);
            }
        }
        for (int i = 0; i < stack.size(); i++) stack.get(i).onCatalogChanged();
    }

    @Override public void setBadge(int n) { paintNav(); }

    private void showModeChooser() {
        chooser = new ModeChooser(this, Util.isTvDevice(this), new ModeChooser.Callback() {
            @Override public void picked(int mode) {
                Prefs.setDeviceMode(mode);
                App.applyMode();
                chooser = null;
                recreate();
            }
        });
        content.setVisibility(View.INVISIBLE);       // под выбором ничего не должно ловить фокус пульта и касания
        if (nav != null) nav.setVisibility(View.INVISIBLE);
        overlay.addView(chooser, new FrameLayout.LayoutParams(-1, -1));
    }

    /** Пульт: стрелки на открытом экране (скриншоты), остальное делает система. */
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        if (e.getAction() == android.view.KeyEvent.ACTION_DOWN && chooser == null) {
            if (Prefs.isTv()) {
                Tv.noteKey(e.getKeyCode());
                if (e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_RIGHT && Tv.enterContent(this)) return true;
                if (e.getKeyCode() == android.view.KeyEvent.KEYCODE_MENU) {          // «Меню» на пульте = долгое нажатие на выбранном элементе
                    View f = getCurrentFocus();
                    if (f != null && f.isLongClickable() && f.performLongClick()) return true;
                }
            }
            Screen t = top();
            if (t != null && t.onKey(e.getKeyCode())) return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override public void onBackPressed() {
        if (chooser != null) return;          // пока не выбран режим интерфейса, «Назад» не закрывает выбор
        Screen t = top();
        if (!stack.isEmpty()) { if (!t.onBack()) pop(); return; }
        if (t != null && t.onBack()) return;
        if (cur != 0) { selectTab(0); return; }
        super.onBackPressed();
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); handleIntent(i); }

    private void handleIntent(Intent i) {
        if (i == null) return;
        if (Intent.ACTION_VIEW.equals(i.getAction()) && i.getData() != null) {
            Links.Target t = Links.parse(i.getData());
            i.setData(null);
            if (t == null) { toast("Эту ссылку Витрина открыть не умеет"); return; }
            Screen cur = top();
            if (!(cur instanceof DetailScreen && ((DetailScreen) cur).pkg.equals(t.pkg))) openApp(null, t.pkg);
            return;
        }
        int tab = i.getIntExtra("open_tab", -1);
        if (tab >= 0 && tab < 3) {
            i.removeExtra("open_tab");
            if (!stack.isEmpty()) closeAll();
            selectTab(tab);
        }
        String p = i.getStringExtra("open_pkg");
        if (p != null) {
            i.removeExtra("open_pkg");
            Screen t = top();
            if (!(t instanceof DetailScreen && ((DetailScreen) t).pkg.equals(p))) openApp(null, p);
        }
    }

    @Override protected void onStart() { super.onStart(); App.visibleActivities++; }
    @Override protected void onStop() { super.onStop(); App.visibleActivities--; }

    @Override protected void onResume() {
        super.onResume();
        Installer.recoverStuck(this);   // кнопка «Установка» не должна зависать, если диалог закрыли
        Screen t = top();
        if (t != null && cur >= 0) t.onShow();
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (Prefs.theme() == 0 && T.isDark(this) != darkAtCreate) { recreate(); return; }
        for (Screen s : new ArrayList<>(stack)) s.onResize();
        if (cur >= 0 && tabs[cur] != null) tabs[cur].onResize();
    }

    @Override protected void onDestroy() {
        if (Updates.listener != null) Updates.listener = null;
        Tv.release(this);
        for (Screen s : stack) s.onDestroy();
        for (Screen s : tabs) if (s != null) s.onDestroy();
        super.onDestroy();
    }

    // ---- разрешение «Установка из неизвестных источников» ----

    static boolean canInstall(Context c) {
        return Build.VERSION.SDK_INT < 26 || c.getPackageManager().canRequestPackageInstalls();
    }
    static void askInstallPermission(final Activity a) {
        // До Android 6.0 разрешение выдаётся один раз в «Безопасность → Неизвестные источники»
        final boolean legacy = Build.VERSION.SDK_INT < 23;
        new AlertDialog.Builder(a)
                .setTitle("Нужно разрешение")
                .setMessage(legacy
                        ? "Чтобы устанавливать приложения, включите «Неизвестные источники» в настройках безопасности (Настройки → Безопасность). Затем вернитесь и повторите."
                        : "Чтобы устанавливать приложения, разрешите Витрине установку из этого источника. Затем вернитесь и повторите.")
                .setPositiveButton(legacy ? "Открыть безопасность" : "Открыть настройки", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        try {
                            if (legacy) a.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
                            else a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
                        } catch (Throwable t) { a.startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }
}
