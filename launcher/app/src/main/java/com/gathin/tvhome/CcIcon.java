package com.gathin.tvhome;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import androidx.core.graphics.PathParser;

/**
 * The Control Center's and the sphere sidebar's line icons, drawn from their SVG path on a 24 by 24 grid with round
 * ends. One class with the paths as strings costs a fraction of a vector file per icon in the APK. Tinted like any
 * drawable (setTint, setTintList, an ImageView's or a TextView's tint), following the view's state.
 */
final class CcIcon extends Drawable {
    static final String AIRPLAY = "M5,17H4a2,2 0,0 1,-2,-2V5a2,2 0,0 1,2,-2h16a2,2 0,0 1,2,2v10a2,2 0,0 1,-2,2h-1M12,15l5,6H7z";
    static final String BLUETOOTH = "M7,7l10,10l-5,4V3l5,4L7,17";
    static final String CAST = "M2,8V6a2,2 0,0 1,2,-2h16a2,2 0,0 1,2,2v12a2,2 0,0 1,-2,2h-6M2,12a9,9 0,0 1,8,8M2,16a5,5 0,0 1,4,4M2,20h0.01";
    static final String CLOUD = "M7,18h10a4,4 0,0 0,0.6,-7.95A6,6 0,0 0,6.2,10.1A4,4 0,0 0,7,18z";
    static final String CONTRAST = "M12,3a9,9 0,1 0,0.001,0z";
    static final String DOWNLOAD = "M12,4v12M6,11l6,6l6,-6";
    static final String HOME = "M3,11l9,-7l9,7v9a1,1 0,0 1,-1,1h-5v-6h-6v6H4a1,1 0,0 1,-1,-1z";
    static final String INPUT = "M5,6h14a2,2 0,0 1,2,2v8a2,2 0,0 1,-2,2H5a2,2 0,0 1,-2,-2V8a2,2 0,0 1,2,-2zM10,9l3,3l-3,3M3,12h10";
    static final String LAUNCHER = "M5,5h5v5h-5zM14,5h5v5h-5zM5,14h5v5h-5zM14,14h5v5h-5z";
    static final String MOON = "M20,14.5A8,8 0,1 1,9.5,4a6.5,6.5 0,0 0,10.5,10.5z";
    static final String MUTE = "M4,9v6h4l5,4V5L8,9H4zM17,9l5,6M22,9l-5,6";
    static final String PICTURE = "M12,8a4,4 0,1 0,0.001,0zM12,2v2M12,20v2M2,12h2M20,12h2M4.9,4.9l1.4,1.4M17.7,17.7l1.4,1.4M4.9,19.1l1.4,-1.4M17.7,6.3l1.4,-1.4";
    static final String RAIN = "M7,15h10a3.8,3.8 0,0 0,0.6,-7.55A6,6 0,0 0,6.2,7.3A3.9,3.9 0,0 0,7,15zM8,18.5l-1,2.5M12.5,18.5l-1,2.5M17,18.5l-1,2.5";
    static final String SLIDERS = "M4,6h10M18,6h2M4,12h4M12,12h8M4,18h12M16,4a2,2 0,1 0,0.001,0zM10,10a2,2 0,1 0,0.001,0zM18,16a2,2 0,1 0,0.001,0z";
    static final String SNOW = "M7,15h10a3.8,3.8 0,0 0,0.6,-7.55A6,6 0,0 0,6.2,7.3A3.9,3.9 0,0 0,7,15zM8,19.5h0.01M12,20.5h0.01M16,19.5h0.01";
    /** The picture settings' sun, also the weather's. */
    static final String SUN = PICTURE;
    static final String TIMER = "M12,5a8,8 0,1 0,0.001,0zM12,9v4l2.5,2M9,2h6";
    static final String VOLUME = "M4,9v6h4l5,4V5L8,9H4zM16.5,8.5a5,5 0,0 1,0,7";
    static final String WIFI = "M2,8.5a15,15 0,0 1,20,0M5,12a10,10 0,0 1,14,0M8.5,15.5a5,5 0,0 1,7,0M12,19h0.01";
    /** Filled shapes: play and pause, and the dark half of the contrast icon. */
    static final String PLAY = "M7,5v14l12,-7z";
    static final String PAUSE = "M6,5h4v14H6zM14,5h4v14h-4z";
    private static final String HALF = "M12,3a9,9 0,0 0,0,18z";

    private final Path stroke, fill;
    private final float width;
    private final Path scaled = new Path();
    private final Matrix matrix = new Matrix();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ColorStateList tint = ColorStateList.valueOf(Color.WHITE);
    private int color = Color.WHITE;

    private CcIcon(String stroke, String fill, float width) {
        this.stroke = stroke == null ? null : PathParser.createPathFromPathData(stroke);
        this.fill = fill == null ? null : PathParser.createPathFromPathData(fill);
        this.width = width;
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    /** The icon for one of the paths above, with its usual stroke (or fill). */
    static CcIcon of(String path) {
        if (PLAY.equals(path) || PAUSE.equals(path)) return new CcIcon(null, path, 0);
        if (CONTRAST.equals(path)) return new CcIcon(path, HALF, 2);
        return new CcIcon(path, null, DOWNLOAD.equals(path) ? 3 : 2);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        float scale = Math.min(b.width(), b.height()) / 24f;
        matrix.setScale(scale, scale);
        matrix.postTranslate(b.left + (b.width() - 24 * scale) / 2f, b.top + (b.height() - 24 * scale) / 2f);
        paint.setColor(color);
        paint.setAlpha(Color.alpha(color) * alpha / 255);
        if (fill != null) {
            fill.transform(matrix, scaled);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawPath(scaled, paint);
        }
        if (stroke != null) {
            stroke.transform(matrix, scaled);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(width * scale);
            canvas.drawPath(scaled, paint);
        }
    }

    private int alpha = 255;

    @Override
    public void setAlpha(int alpha) {
        this.alpha = alpha;
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
        invalidateSelf();
    }

    @Override
    public void setTintList(ColorStateList list) {
        tint = list == null ? ColorStateList.valueOf(Color.WHITE) : list;
        onStateChange(getState());
        invalidateSelf();
    }

    @Override
    public boolean isStateful() {
        return tint.isStateful();
    }

    @Override
    protected boolean onStateChange(int[] state) {
        int next = tint.getColorForState(state, tint.getDefaultColor());
        if (next == color) return false;
        color = next;
        return true;
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
