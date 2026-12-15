package com.uniqueselect.browser;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Crisp Canvas-drawn vector icons compatible with API 19 through API 37+.
 */
public final class BrowserIcons {
    public static final int ICON_BACK = 1;
    public static final int ICON_FORWARD = 2;
    public static final int ICON_HOME = 3;
    public static final int ICON_TABS = 4;
    public static final int ICON_TOOLS = 5;
    public static final int ICON_RELOAD = 6;
    public static final int ICON_STOP = 7;
    public static final int ICON_STAR_OUTLINE = 8;
    public static final int ICON_STAR_FILLED = 9;
    public static final int ICON_LOCK = 10;
    public static final int ICON_WARN = 11;
    public static final int ICON_SHIELD = 12;

    private BrowserIcons() {}

    public static Drawable create(final int type, final int color, final int sizePx) {
        return new Drawable() {
            private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

            {
                stroke.setColor(color);
                stroke.setStyle(Paint.Style.STROKE);
                stroke.setStrokeCap(Paint.Cap.ROUND);
                stroke.setStrokeJoin(Paint.Join.ROUND);

                fill.setColor(color);
                fill.setStyle(Paint.Style.FILL);
            }

            @Override
            public void draw(Canvas canvas) {
                int w = getBounds().width();
                int h = getBounds().height();
                if (w <= 0) w = sizePx;
                if (h <= 0) h = sizePx;
                float s = Math.min(w, h) / 24f;
                float ox = getBounds().left + (w - 24f * s) * 0.5f;
                float oy = getBounds().top + (h - 24f * s) * 0.5f;

                canvas.save();
                canvas.translate(ox, oy);
                stroke.setStrokeWidth(2.1f * s);

                Path p = new Path();
                switch (type) {
                    case ICON_BACK:
                        p.moveTo(15f * s, 5f * s);
                        p.lineTo(8f * s, 12f * s);
                        p.lineTo(15f * s, 19f * s);
                        canvas.drawPath(p, stroke);
                        break;

                    case ICON_FORWARD:
                        p.moveTo(9f * s, 5f * s);
                        p.lineTo(16f * s, 12f * s);
                        p.lineTo(9f * s, 19f * s);
                        canvas.drawPath(p, stroke);
                        break;

                    case ICON_HOME:
                        p.moveTo(4f * s, 10.5f * s);
                        p.lineTo(12f * s, 4f * s);
                        p.lineTo(20f * s, 10.5f * s);
                        p.moveTo(6f * s, 9.5f * s);
                        p.lineTo(6f * s, 19.5f * s);
                        p.lineTo(18f * s, 19.5f * s);
                        p.lineTo(18f * s, 9.5f * s);
                        canvas.drawPath(p, stroke);
                        break;

                    case ICON_TABS:
                        RectF r = new RectF(4.5f * s, 4.5f * s, 19.5f * s, 19.5f * s);
                        canvas.drawRoundRect(r, 3.2f * s, 3.2f * s, stroke);
                        break;

                    case ICON_TOOLS:
                        canvas.drawLine(4f * s, 6f * s, 20f * s, 6f * s, stroke);
                        canvas.drawLine(4f * s, 12f * s, 20f * s, 12f * s, stroke);
                        canvas.drawLine(4f * s, 18f * s, 20f * s, 18f * s, stroke);
                        canvas.drawCircle(9f * s, 6f * s, 1.8f * s, fill);
                        canvas.drawCircle(15f * s, 12f * s, 1.8f * s, fill);
                        canvas.drawCircle(10f * s, 18f * s, 1.8f * s, fill);
                        break;

                    case ICON_RELOAD:
                        RectF arc = new RectF(4.5f * s, 4.5f * s, 19.5f * s, 19.5f * s);
                        canvas.drawArc(arc, -45f, 285f, false, stroke);
                        p.moveTo(15.5f * s, 3.5f * s);
                        p.lineTo(19.5f * s, 6.8f * s);
                        p.lineTo(14.8f * s, 8.6f * s);
                        canvas.drawPath(p, stroke);
                        break;

                    case ICON_STOP:
                        canvas.drawLine(6.5f * s, 6.5f * s, 17.5f * s, 17.5f * s, stroke);
                        canvas.drawLine(17.5f * s, 6.5f * s, 6.5f * s, 17.5f * s, stroke);
                        break;

                    case ICON_STAR_OUTLINE:
                    case ICON_STAR_FILLED:
                        p.moveTo(12f * s, 3f * s);
                        p.lineTo(14.8f * s, 8.7f * s);
                        p.lineTo(21f * s, 9.6f * s);
                        p.lineTo(16.5f * s, 14f * s);
                        p.lineTo(17.6f * s, 20.2f * s);
                        p.lineTo(12f * s, 17.2f * s);
                        p.lineTo(6.4f * s, 20.2f * s);
                        p.lineTo(7.5f * s, 14f * s);
                        p.lineTo(3f * s, 9.6f * s);
                        p.lineTo(9.2f * s, 8.7f * s);
                        p.close();
                        if (type == ICON_STAR_FILLED) {
                            canvas.drawPath(p, fill);
                        } else {
                            canvas.drawPath(p, stroke);
                        }
                        break;

                    case ICON_LOCK:
                        RectF body = new RectF(5.5f * s, 10.5f * s, 18.5f * s, 20f * s);
                        canvas.drawRoundRect(body, 2.2f * s, 2.2f * s, stroke);
                        RectF shackle = new RectF(8f * s, 4.5f * s, 16f * s, 13f * s);
                        canvas.drawArc(shackle, 180f, 180f, false, stroke);
                        break;

                    case ICON_WARN:
                        p.moveTo(12f * s, 4f * s);
                        p.lineTo(20.5f * s, 19f * s);
                        p.lineTo(3.5f * s, 19f * s);
                        p.close();
                        canvas.drawPath(p, stroke);
                        canvas.drawLine(12f * s, 9.5f * s, 12f * s, 13.8f * s, stroke);
                        canvas.drawCircle(12f * s, 16.6f * s, 0.9f * s, fill);
                        break;

                    case ICON_SHIELD:
                        p.moveTo(12f * s, 3f * s);
                        p.lineTo(19.5f * s, 6.2f * s);
                        p.lineTo(19.5f * s, 12f * s);
                        p.quadTo(19.5f * s, 17.5f * s, 12f * s, 21f * s);
                        p.quadTo(4.5f * s, 17.5f * s, 4.5f * s, 12f * s);
                        p.lineTo(4.5f * s, 6.2f * s);
                        p.close();
                        canvas.drawPath(p, stroke);
                        break;
                }
                canvas.restore();
            }

            @Override
            public void setAlpha(int alpha) {
                stroke.setAlpha(alpha);
                fill.setAlpha(alpha);
            }

            @Override
            public void setColorFilter(ColorFilter cf) {
                stroke.setColorFilter(cf);
                fill.setColorFilter(cf);
            }

            @Override
            public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }

            @Override
            public int getIntrinsicWidth() {
                return sizePx;
            }

            @Override
            public int getIntrinsicHeight() {
                return sizePx;
            }
        };
    }
}
