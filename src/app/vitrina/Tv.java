package app.vitrina;

import android.app.Activity;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.EditText;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

/**
 * Управление пультом (D-pad): все нажимаемые элементы получают фокус и заметную рамку, а после перерисовки экрана
 * фокус не теряется. Включается только в режиме «Телевизор» (и на экране выбора режима).
 */
final class Tv {
    private Tv() { }

    private static final WeakHashMap<View, Boolean> done = new WeakHashMap<>();
    private static boolean pending;

    // Фокус и левая панель: при перерисовке экрана система отдаёт фокус первому элементу окна, то есть панели
    private static View navView;
    private static ViewGroup contentRef, overlayRef;
    private static boolean inContent;
    private static long leftKeyAt;

    /** Нажатие клавиши пульта: «влево» — это осознанный переход в левую панель. */
    static void noteKey(int keyCode) {
        if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) leftKeyAt = System.currentTimeMillis();
    }

    /** Рамка вокруг элемента, на котором стоит фокус. */
    static Drawable ring() {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(UI.dp(T.r(14)));
        g.setStroke(Math.max(2, UI.dp(3)), T.accent);
        g.setColor(UI.alpha(T.accent, 0.12f));
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, g);
        s.addState(new int[]{}, new ColorDrawable(0));
        return s;
    }

    static void makeFocusable(View v) {
        if (done.containsKey(v)) return;
        done.put(v, Boolean.TRUE);
        if (v instanceof EditText) return;                     // поле ввода и так получает фокус
        v.setFocusable(true);
        v.setFocusableInTouchMode(false);
        if (android.os.Build.VERSION.SDK_INT >= 26) v.setDefaultFocusHighlightEnabled(false);
        if (android.os.Build.VERSION.SDK_INT >= 23) {         // setForeground есть только с Android 6.0
            Drawable old = v.getForeground();
            v.setForeground(old == null ? ring() : new LayerDrawable(new Drawable[]{old, ring()}));
        }
    }

    private static boolean candidate(View v) {
        if (v instanceof TextView && ((TextView) v).isTextSelectable()) {
            ((TextView) v).setTextIsSelectable(false);      // не кнопка: такой текст перехватывал бы стрелки пульта
            return false;
        }
        if (!v.isClickable() || !v.isEnabled() || v.getVisibility() != View.VISIBLE) return false;
        // Подложки на весь экран (затемнение, окно экрана) фокуса не получают, только настоящие кнопки и карточки
        View rootView = v.getRootView();
        long screen = (long) rootView.getWidth() * rootView.getHeight();
        long own = (long) v.getWidth() * v.getHeight();
        return own > 0 && (screen == 0 || own < screen * 0.6);
    }

    static void scan(View v) {
        if (candidate(v)) makeFocusable(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) scan(g.getChildAt(i));
        }
    }

    /** Первый элемент, на который можно поставить фокус (в порядке обхода сверху вниз). */
    static View first(View v) {
        boolean leafOrButton = !(v instanceof ViewGroup) || v.isClickable();
        if (leafOrButton && v.isShown() && v.isFocusable() && v.getWidth() > 0 && v.getHeight() > 0) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = first(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    /** Если фокуса нет (экран перерисовался), ставим его на первый элемент открытого экрана. */
    static void ensureFocus(Activity a, ViewGroup content, ViewGroup overlay) {
        if (!a.hasWindowFocus()) return;
        View f = a.getCurrentFocus();
        if (f instanceof EditText) return;
        if (f != null && f.isShown() && f.isFocusable()) return;
        View layer = topLayer();
        View t = layer == null ? null : startElement(layer);
        if (t != null) t.requestFocus();
    }

    private static boolean inside(View v, View ancestor) {
        for (View p = v; p != null; p = p.getParent() instanceof View ? (View) p.getParent() : null) if (p == ancestor) return true;
        return false;
    }

    private static List<View> stackRef;
    private static final WeakHashMap<View, Integer> lastByLayer = new WeakHashMap<>();   // где стоял фокус на каждом экране

    private static View topLayer() {
        if (stackRef != null && !stackRef.isEmpty()) return stackRef.get(stackRef.size() - 1);
        return contentRef;
    }

    private static final WeakHashMap<View, Boolean> preferred = new WeakHashMap<>();

    /** Отмечает контейнер, где лежит главное действие экрана: фокус при открытии ставится туда, а не на «назад». */
    static void prefer(View v) { preferred.put(v, Boolean.TRUE); }

    private static View findPreferred(View v) {
        if (preferred.containsKey(v)) {
            View f = first(v);
            if (f != null) return f;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findPreferred(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    private static View startElement(View layer) {
        View t = findPreferred(layer);
        return t != null ? t : first(layer);
    }

    /** «Вправо» из левой панели: на то место экрана, где вы были (а не на ближайший по геометрии элемент). */
    static boolean enterContent(Activity a) {
        View f = a.getCurrentFocus();
        if (navView == null || f == null || !inside(f, navView)) return false;
        View layer = topLayer();
        if (layer == null) return false;
        List<View> fs = new ArrayList<>();
        collect(layer, fs);
        if (fs.isEmpty()) return false;
        Integer was = lastByLayer.get(layer);
        View t = was != null ? fs.get(Math.max(0, Math.min(was, fs.size() - 1))) : startElement(layer);
        if (t == null) return false;
        inContent = true;
        t.requestFocus();
        return true;
    }

    /** Активность закрыта: не держим ссылки на её виды. */
    static void release(Activity a) {
        if (contentRef == null || contentRef.getContext() != a) return;      // уже подключена новая активность — её ссылки не трогаем
        navView = null; contentRef = null; overlayRef = null; stackRef = null; inContent = false;
    }

    /** Открыли новый экран: ставим фокус на его первый элемент (старый экран под ним фокус не принимает). */
    static void focusTop() {
        App.main.postDelayed(new Runnable() {
            @Override public void run() {
                View layer = topLayer();
                if (layer == null) return;
                View t = startElement(layer);
                if (t != null) t.requestFocus();
            }
        }, 100);
    }

    /** Элементы открытого экрана, на которые можно поставить фокус, в порядке обхода. */
    private static void collect(View v, List<View> out) {
        boolean leafOrButton = !(v instanceof ViewGroup) || v.isClickable();
        if (leafOrButton && v.isShown() && v.isFocusable() && v.getWidth() > 0 && v.getHeight() > 0) out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
        }
    }

    /** Возвращает фокус на то же по счёту место открытого экрана (после перерисовки списка). */
    private static void restoreContentFocus(final Activity a, final int attempt) {
        View layer = topLayer();
        List<View> fs = new ArrayList<>();
        if (layer != null) collect(layer, fs);
        if (fs.isEmpty()) {
            if (attempt < 4) App.main.postDelayed(new Runnable() {
                @Override public void run() { restoreContentFocus(a, attempt + 1); }
            }, 100);
            return;
        }
        Integer was = lastByLayer.get(layer);
        fs.get(Math.max(0, Math.min(was == null ? 0 : was, fs.size() - 1))).requestFocus();
    }

    static void install(final Activity a, final ViewGroup content, final ViewGroup overlay, View nav, List<View> stackViews) {
        navView = nav;
        contentRef = content;
        overlayRef = overlay;
        stackRef = stackViews;
        inContent = false;
        final View decor = a.getWindow().getDecorView();
        decor.getViewTreeObserver().addOnGlobalFocusChangeListener(new ViewTreeObserver.OnGlobalFocusChangeListener() {
            @Override public void onGlobalFocusChanged(View oldFocus, View newFocus) {
                if (newFocus == null || navView == null) return;
                if (!inside(newFocus, navView)) {
                    inContent = true;
                    View layer = topLayer();
                    if (layer != null) {
                        List<View> fs = new ArrayList<>();
                        collect(layer, fs);
                        int i = fs.indexOf(newFocus);
                        if (i >= 0) lastByLayer.put(layer, i);
                    }
                    return;
                }
                // Фокус попал в левую панель. Это нормально, если пользователь нажал «влево» или уже был в панели.
                boolean wanted = System.currentTimeMillis() - leftKeyAt < 700 || !inContent;
                if (wanted) { inContent = false; return; }
                // Иначе экран перерисовался, и система сама отдала фокус панели: возвращаем его на прежнее место
                App.main.postDelayed(new Runnable() {
                    @Override public void run() {
                        View f = a.getCurrentFocus();
                        if (f != null && inside(f, navView) && System.currentTimeMillis() - leftKeyAt >= 700) restoreContentFocus(a, 0);
                    }
                }, 120);
            }
        });
        decor.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override public void onGlobalLayout() {
                if (pending) return;
                pending = true;
                App.main.postDelayed(new Runnable() {
                    @Override public void run() {
                        pending = false;
                        scan(decor);
                        ensureFocus(a, content, overlay);
                    }
                }, 60);
            }
        });
    }
}
