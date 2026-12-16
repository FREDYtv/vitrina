package app.vitrina;

import android.app.Activity;

public interface Host {
    void push(Screen s);
    void pop();
    /** Закрыть все открытые страницы и вернуться на главную. */
    void home();
    /** Сколько страниц будет открыто поверх вкладок, считая ту, что сейчас строится. */
    int depth();
    void openApp(Models.Brief preview, String pkg);
    void openSearch(String query);
    void toast(String s);
    void restartTheme();
    /** Каталог (смартфон / ТВ) сменили: главная пересобирается, открытые экраны остаются на месте. */
    void catalogChanged();
    void setBadge(int n);
    Activity activity();
}
