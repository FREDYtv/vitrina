package app.vitrina;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

/** Палитра приложения. Пересчитывается при каждом создании Activity. */
public class T {
    static boolean dark;
    static int bg, surface, surface2, text, text2, outline, accent, onAccent, accentSoft, danger, star, ok;

    static final String[] ACCENT_NAMES = {"Индиго", "Бирюза", "Зелёный", "Оранжевый", "Розовый", "Синий"};
    static final int[] ACCENT_LIGHT = {0xFF4C5BD4, 0xFF00796B, 0xFF2E7D32, 0xFFD84A00, 0xFFC2185B, 0xFF0B6BCB};
    static final int[] ACCENT_DARK = {0xFFAAB3FF, 0xFF4DD0C0, 0xFF7ED68A, 0xFFFFB27A, 0xFFFF8FB8, 0xFF8EC5FF};

    static boolean isDark(Context c) {
        int t = Prefs.theme();
        if (t == 1) return false;
        if (t == 2) return true;
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    static void apply(Context c) {
        dark = isDark(c);
        int a = Prefs.accent();
        if (a < 0 || a >= ACCENT_LIGHT.length) a = 0;
        if (dark) {
            bg = 0xFF1A1C22; surface = 0xFF262A32; surface2 = 0xFF323744;
            text = 0xFFF4F5F9; text2 = 0xFFB9BECA; outline = 0xFF3F4451;
            if (Prefs.amoled()) { bg = 0xFF000000; surface = 0xFF0F0F12; surface2 = 0xFF1A1B1F; outline = 0xFF25262B; }
            accent = ACCENT_DARK[a]; star = 0xFFFFC857; danger = 0xFFFF8A80; ok = 0xFF7ED68A;
        } else {
            bg = 0xFFF6F7FB; surface = 0xFFFFFFFF; surface2 = 0xFFEBEDF3;
            text = 0xFF16181D; text2 = 0xFF626874; outline = 0xFFDDE0E8;
            accent = ACCENT_LIGHT[a]; star = 0xFFF5A300; danger = 0xFFC62828; ok = 0xFF2E7D32;
        }
        double lum = (0.299 * Color.red(accent) + 0.587 * Color.green(accent) + 0.114 * Color.blue(accent)) / 255.0;
        onAccent = lum > 0.6 ? 0xFF10131F : 0xFFFFFFFF;
        accentSoft = mix(accent, bg, dark ? 0.20f : 0.12f);
    }

    static int mix(int fg, int bgc, float f) {
        int r = (int) (Color.red(fg) * f + Color.red(bgc) * (1 - f));
        int g = (int) (Color.green(fg) * f + Color.green(bgc) * (1 - f));
        int b = (int) (Color.blue(fg) * f + Color.blue(bgc) * (1 - f));
        return Color.rgb(r, g, b);
    }
}
