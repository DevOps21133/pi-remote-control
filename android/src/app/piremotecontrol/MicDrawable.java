package app.piremotecontrol;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** A small microphone glyph drawn in code, so the app needs no image files. */
final class MicDrawable extends Drawable {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);

    MicDrawable(int color) {
        fill.setColor(color);
        stroke.setColor(color);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    public void draw(Canvas c) {
        float w = getBounds().width(), h = getBounds().height();
        float cx = getBounds().exactCenterX(), cy = getBounds().exactCenterY();
        float u = Math.min(w, h) / 24f; // drawn on a 24-unit grid
        stroke.setStrokeWidth(1.8f * u);
        c.drawRoundRect(new RectF(cx - 3 * u, cy - 8 * u, cx + 3 * u, cy + 2 * u), 3 * u, 3 * u, fill);
        c.drawArc(new RectF(cx - 6 * u, cy - 6 * u, cx + 6 * u, cy + 5.5f * u), 0, 180, false, stroke);
        c.drawLine(cx, cy + 5.5f * u, cx, cy + 8.5f * u, stroke);
        c.drawLine(cx - 3 * u, cy + 8.5f * u, cx + 3 * u, cy + 8.5f * u, stroke);
    }

    @Override
    public void setAlpha(int a) {
        fill.setAlpha(a);
        stroke.setAlpha(a);
    }

    @Override
    public void setColorFilter(ColorFilter f) {
        fill.setColorFilter(f);
        stroke.setColorFilter(f);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
