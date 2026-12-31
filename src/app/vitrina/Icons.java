package app.vitrina;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/** Набор иконок, нарисованных на Canvas в сетке 24×24. Никаких внешних ресурсов. */
public class Icons {
    static final int BACK = 0, CLOSE = 1, SEARCH = 2, HISTORY = 3, STAR = 4, HOME = 5, UPDATE = 6,
            SETTINGS = 7, ARROW_UL = 8, SHARE = 9, CHEV_R = 10, CHEV_D = 11, CHECK = 12, REFRESH = 13,
            INFO = 14, LIST = 15, BELL = 16, TRASH = 17, WIFI = 18, SHIELD = 19, CONTRAST = 20, TV = 21, MOON = 22, BOOKMARK = 23, BOOKMARK_FILLED = 24, HEART = 25, TELEGRAM = 26;

    static Drawable get(int type, int color) { return new Ic(type, color); }

    static class Ic extends Drawable {
        final int type;
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

        Ic(int type, int color) {
            this.type = type;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(2f);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            stroke.setColor(color);
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(color);
        }

        @Override public void draw(Canvas c) {
            int w = getBounds().width(), h = getBounds().height();
            c.save();
            c.translate(getBounds().left, getBounds().top);
            c.scale(w / 24f, h / 24f);
            Paint s = stroke;
            switch (type) {
                case BACK:
                    c.drawLine(20, 12, 4, 12, s);
                    poly(c, 10, 6, 4, 12, 10, 18);
                    break;
                case CLOSE:
                    c.drawLine(6, 6, 18, 18, s);
                    c.drawLine(18, 6, 6, 18, s);
                    break;
                case SEARCH:
                    c.drawCircle(10.5f, 10.5f, 6.5f, s);
                    c.drawLine(15.5f, 15.5f, 20, 20, s);
                    break;
                case HISTORY:
                    c.drawCircle(12, 12, 8.5f, s);
                    poly(c, 12, 7, 12, 12, 15.5f, 14);
                    break;
                case STAR: {
                    Path p = new Path();
                    for (int i = 0; i < 10; i++) {
                        double ang = -Math.PI / 2 + i * Math.PI / 5;
                        float r = (i % 2 == 0) ? 10f : 4.4f;
                        float x = (float) (12 + r * Math.cos(ang)), y = (float) (12.8 + r * Math.sin(ang));
                        if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
                    }
                    p.close();
                    fill.setStrokeJoin(Paint.Join.ROUND);
                    c.drawPath(p, fill);
                    break;
                }
                case HOME: {
                    poly(c, 3.5f, 11.5f, 12, 4, 20.5f, 11.5f);
                    poly(c, 5.5f, 10, 5.5f, 20, 18.5f, 20, 18.5f, 10);
                    poly(c, 10, 20, 10, 14.5f, 14, 14.5f, 14, 20);
                    break;
                }
                case UPDATE:
                    c.drawLine(12, 4, 12, 15, s);
                    poly(c, 7, 10.5f, 12, 15.5f, 17, 10.5f);
                    poly(c, 5, 15, 5, 20, 19, 20, 19, 15);
                    break;
                case SETTINGS:
                    c.drawLine(4, 6, 6.5f, 6, s); c.drawLine(11.5f, 6, 20, 6, s); c.drawCircle(9, 6, 2.5f, s);
                    c.drawLine(4, 12, 11.5f, 12, s); c.drawLine(16.5f, 12, 20, 12, s); c.drawCircle(14, 12, 2.5f, s);
                    c.drawLine(4, 18, 5.5f, 18, s); c.drawLine(10.5f, 18, 20, 18, s); c.drawCircle(8, 18, 2.5f, s);
                    break;
                case ARROW_UL:
                    c.drawLine(17, 17, 7, 7, s);
                    poly(c, 7, 15, 7, 7, 15, 7);
                    break;
                case SHARE:
                    c.drawCircle(6, 12, 2.5f, s); c.drawCircle(18, 6, 2.5f, s); c.drawCircle(18, 18, 2.5f, s);
                    c.drawLine(8.2f, 10.8f, 15.8f, 7.2f, s); c.drawLine(8.2f, 13.2f, 15.8f, 16.8f, s);
                    break;
                case CHEV_R: poly(c, 9, 6, 15, 12, 9, 18); break;
                case CHEV_D: poly(c, 6, 9, 12, 15, 18, 9); break;
                case CHECK: poly(c, 5, 12.5f, 10, 17.5f, 19, 7); break;
                case TELEGRAM: {
                    Path p = new Path();
                    p.moveTo(21, 3.5f);
                    p.lineTo(3, 10.6f);
                    p.lineTo(8.6f, 12.8f);
                    p.lineTo(10.8f, 19.6f);
                    p.lineTo(14, 15.4f);
                    p.lineTo(18.2f, 18.6f);
                    p.close();
                    c.drawPath(p, s);
                    c.drawLine(8.6f, 12.8f, 21, 3.5f, s);
                    break;
                }
                case HEART: {
                    Path p = new Path();
                    p.moveTo(12, 20);
                    p.cubicTo(4, 14.5f, 3, 10.5f, 3, 8.2f);
                    p.cubicTo(3, 5.6f, 5, 4, 7.2f, 4);
                    p.cubicTo(9.2f, 4, 11, 5.2f, 12, 7);
                    p.cubicTo(13, 5.2f, 14.8f, 4, 16.8f, 4);
                    p.cubicTo(19, 4, 21, 5.6f, 21, 8.2f);
                    p.cubicTo(21, 10.5f, 20, 14.5f, 12, 20);
                    p.close();
                    c.drawPath(p, s);
                    break;
                }
                case BOOKMARK:
                case BOOKMARK_FILLED: {
                    Path p = new Path();
                    p.moveTo(6.5f, 4); p.lineTo(17.5f, 4); p.lineTo(17.5f, 20.5f); p.lineTo(12, 16); p.lineTo(6.5f, 20.5f); p.close();
                    if (type == BOOKMARK_FILLED) c.drawPath(p, fill);
                    c.drawPath(p, s);
                    break;
                }
                case INFO:
                    c.drawCircle(12, 12, 9.5f, s);
                    c.drawLine(12, 11, 12, 16.5f, s);
                    c.drawCircle(12, 7.9f, 1.15f, fill);
                    break;
                case LIST:
                    c.drawLine(9, 7, 20, 7, s); c.drawLine(9, 12, 20, 12, s); c.drawLine(9, 17, 20, 17, s);
                    c.drawCircle(5, 7, 1.3f, fill); c.drawCircle(5, 12, 1.3f, fill); c.drawCircle(5, 17, 1.3f, fill);
                    break;
                case BELL: {
                    Path p = new Path();
                    p.moveTo(6, 17); p.lineTo(6, 11);
                    p.cubicTo(6, 7.6f, 8.6f, 5.5f, 12, 5.5f);
                    p.cubicTo(15.4f, 5.5f, 18, 7.6f, 18, 11);
                    p.lineTo(18, 17);
                    c.drawPath(p, s);
                    c.drawLine(4.5f, 17, 19.5f, 17, s);
                    c.drawLine(10, 20.5f, 14, 20.5f, s);
                    break;
                }
                case TRASH:
                    c.drawLine(4.5f, 7, 19.5f, 7, s);
                    poly(c, 9, 7, 9, 4.5f, 15, 4.5f, 15, 7);
                    poly(c, 6.5f, 7, 7.5f, 20, 16.5f, 20, 17.5f, 7);
                    c.drawLine(10.5f, 10.5f, 10.5f, 16.5f, s); c.drawLine(13.5f, 10.5f, 13.5f, 16.5f, s);
                    break;
                case WIFI: {
                    for (float r : new float[]{4.5f, 8.5f, 12.5f}) {
                        Path p = new Path();
                        p.addArc(new android.graphics.RectF(12 - r, 19 - r, 12 + r, 19 + r), -135, 90);   // addArc(RectF, …) есть с API 1
                        c.drawPath(p, s);
                    }
                    c.drawCircle(12, 19, 1.3f, fill);
                    break;
                }
                case SHIELD: {
                    Path p = new Path();
                    p.moveTo(12, 3.5f); p.lineTo(19.5f, 6.5f); p.lineTo(19.5f, 12);
                    p.cubicTo(19.5f, 16.5f, 16.5f, 19.5f, 12, 21);
                    p.cubicTo(7.5f, 19.5f, 4.5f, 16.5f, 4.5f, 12);
                    p.lineTo(4.5f, 6.5f); p.close();
                    c.drawPath(p, s);
                    poly(c, 8.5f, 12, 11, 14.5f, 15.5f, 9.5f);
                    break;
                }
                case CONTRAST: {
                    c.drawCircle(12, 12, 8.5f, s);
                    Path p = new Path();
                    p.moveTo(12, 3.5f);
                    p.addArc(new android.graphics.RectF(3.5f, 3.5f, 20.5f, 20.5f), 270, -180);
                    p.close();
                    c.drawPath(p, fill);
                    break;
                }
                case TV:
                    c.drawRoundRect(new android.graphics.RectF(3.5f, 5.5f, 20.5f, 17), 2.5f, 2.5f, s);   // вариант с RectF есть с API 1
                    c.drawLine(8.5f, 20.5f, 15.5f, 20.5f, s);
                    break;
                case MOON: {
                    Path a = new Path(), b = new Path();
                    a.addCircle(12, 12, 8.5f, Path.Direction.CW);
                    b.addCircle(16.5f, 8.5f, 7, Path.Direction.CW);
                    a.op(b, Path.Op.DIFFERENCE);
                    c.drawPath(a, fill);
                    break;
                }
                case REFRESH: {
                    Path p = new Path();
                    p.addArc(new android.graphics.RectF(4.5f, 4.5f, 19.5f, 19.5f), -40, 290);
                    c.drawPath(p, s);
                    poly(c, 19.5f, 3.5f, 19.5f, 8.5f, 14.5f, 8.5f);
                    break;
                }
            }
            c.restore();
        }

        private void poly(Canvas c, float... pts) {
            Path p = new Path();
            p.moveTo(pts[0], pts[1]);
            for (int i = 2; i < pts.length; i += 2) p.lineTo(pts[i], pts[i + 1]);
            c.drawPath(p, stroke);
        }

        @Override public void setAlpha(int a) { stroke.setAlpha(a); fill.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { stroke.setColorFilter(f); fill.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
