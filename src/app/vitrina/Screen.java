package app.vitrina;

import android.content.Context;
import android.view.View;

public abstract class Screen {
    Host host;
    Context ctx;
    View view;

    abstract View build(Context c);
    void onShow() { }
    void onHide() { }
    void onDestroy() { }
    /** true — экран сам обработал «назад». */
    boolean onBack() { return false; }
    /** Каталог (смартфон / ТВ) сменили, экран может обновить содержимое. */
    void onCatalogChanged() { }

    /** Клавиши пульта (стрелки): true — экран обработал нажатие. */
    boolean onKey(int keyCode) { return false; }
    void onUpdatesChanged() { }
    /** Максимальная ширина содержимого в dp; на планшетах контент центрируется. */
    int maxWidthDp() { return Prefs.isTv() ? 1600 : 760; }
    /** Размер окна изменился (поворот планшета). */
    void onResize() { }
}
