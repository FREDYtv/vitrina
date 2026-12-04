package app.vitrina;

/** Расчёт размеров для кеша картинок (без Android-классов — проверяется обычным JVM-тестом). */
final class ImgMath {
    private ImgMath() { }

    /** Размер, до которого уменьшаем картинку: cover — заполнить рамку, иначе — вписать. Не увеличиваем. */
    static int[] target(int w, int h, int boxW, int boxH, boolean cover) {
        double sx = (double) boxW / w, sy = (double) boxH / h;
        double s = cover ? Math.max(sx, sy) : Math.min(sx, sy);
        if (s > 1) s = 1;
        return new int[]{Math.max(1, (int) Math.round(w * s)), Math.max(1, (int) Math.round(h * s))};
    }

    /** Максимальная степень двойки для inSampleSize, при которой картинка всё ещё не меньше целевой. */
    static int sample(int w, int h, int tw, int th) {
        int ss = 1;
        while (w / (ss * 2) >= tw && h / (ss * 2) >= th) ss *= 2;
        return ss;
    }
}
