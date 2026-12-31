package app.vitrina;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

/** Палитра приложения. Пересчитывается при каждом создании Activity. */
public class T {
    static boolean dark;
    /** Ретро-стиль в духе Android 4 (Holo): другая палитра, прямые углы, без волн и «пилюль». */
    static boolean retro;
    static int bg, surface, surface2, text, text2, outline, accent, onAccent, accentSoft, danger, star, ok;

    static final String[] STYLE_NAMES = {"Современный", "Ретро (Android 4)"};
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

    /** Скругление углов: в ретро-стиле (как и в Android 4) углы прямые. */
    static float r(float rDp) { return retro ? 0f : rDp; }

    static void apply(Context c) {
        dark = isDark(c);
        retro = Prefs.style() == 1;
        int a = Prefs.accent();
        if (a < 0 || a >= ACCENT_LIGHT.length) a = 0;
        if (retro) {
            // Holo-палитра Android 4.x: тёмный/светлый серый фон и фирменный синий #33B5E5
            if (dark) {
                bg = 0xFF000000; surface = 0xFF1D2127; surface2 = 0xFF2E333D;
                text = 0xFFECECEC; text2 = 0xFFA6ADB8; outline = 0xFF3B424E;
            } else {
                bg = 0xFFE8E8E8; surface = 0xFFF5F5F5; surface2 = 0xFFDCDCDC;
                text = 0xFF111111; text2 = 0xFF555555; outline = 0xFFB8B8B8;
            }
            accent = 0xFF33B5E5; star = dark ? 0xFFFFBB33 : 0xFFEE9900;
            danger = dark ? 0xFFFF4444 : 0xFFCC0000; ok = dark ? 0xFF99CC00 : 0xFF669900;
        } else if (dark) {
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
        accentSoft = mix(accent, bg, retro ? (dark ? 0.26f : 0.16f) : (dark ? 0.20f : 0.12f));
    }

    static int mix(int fg, int bgc, float f) {
        int r = (int) (Color.red(fg) * f + Color.red(bgc) * (1 - f));
        int g = (int) (Color.green(fg) * f + Color.green(bgc) * (1 - f));
        int b = (int) (Color.blue(fg) * f + Color.blue(bgc) * (1 - f));
        return Color.rgb(r, g, b);
    }
}
