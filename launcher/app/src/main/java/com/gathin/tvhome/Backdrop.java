package com.gathin.tvhome;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;
import java.util.Random;

/**
 * The launcher's own backdrop (config.xml background_*, or a theme's "background" object): a colour, a linear,
 * radial or conic gradient, or a slow animation over that gradient (breathe, aurora, mosaic, ascii, particles,
 * dots, plasma). Off by default: with no background type the view is gone and Home looks as before.
 *
 * What it costs: a still backdrop is drawn once, like background_color. An animation redraws at most 30 times a
 * second (ascii 7, mosaic 15), stops whenever Home is covered (setRunning), and the two that fill the screen with
 * soft colour, aurora and plasma, paint a 480x270 bitmap that is stretched over the screen, as SkyView does, so the
 * stretch does the blurring. With reduced motion, on a low-RAM TV, or with "eco": true, an animation is drawn once
 * and stays still.
 */
public class Backdrop extends View {

    /** What to draw, read from config.xml and overlaid by a theme. */
    static final class Spec {
        String type = "";
        String shape = "linear";
        int angle = 135;
        float originX = 0f, originY = 0f;
        int[] colors = PALETTES[0];
        /** The named palette in use, or -1 for background_colors; lighten() swaps a named one for its light twin. */
        int paletteIndex = 0;
        /** A colour chosen on the TV (COLOURS), or -1. */
        int colourIndex = -1;
        String animation = "aurora";
        float speed = 1f;
        int dim;
        boolean grain = true;
        boolean eco;

        boolean on() {
            return "color".equals(type) || "gradient".equals(type) || "animated".equals(type);
        }

        static Spec fromResources(Resources res) {
            Spec s = new Spec();
            s.type = res.getString(R.string.background_type).trim();
            s.shape = res.getString(R.string.background_shape).trim();
            s.angle = res.getInteger(R.integer.background_angle);
            s.origin(res.getString(R.string.background_origin));
            s.palette(res.getString(R.string.background_palette));
            String[] colors = res.getStringArray(R.array.background_colors);
            if (colors.length > 0) s.colors(colors);
            s.animation = res.getString(R.string.background_animation).trim();
            s.speed(res.getString(R.string.background_speed));
            s.dim = clamp(res.getInteger(R.integer.background_dim), 0, 80);
            s.grain = res.getBoolean(R.bool.background_grain);
            return s;
        }

        /** {@code "background": {"type": "animated", "shape": "radial", "origin": "top-left", "palette": "night",
         *  "animation": "aurora", "speed": "slow", "dim": 20}}; a key that is missing or wrong keeps config.xml's. */
        Spec overlay(JSONObject o) {
            if (o == null) return this;
            type = o.optString("type", type).trim();
            shape = o.optString("shape", shape).trim();
            angle = o.optInt("angle", angle);
            if (o.has("origin")) origin(o.optString("origin"));
            if (o.has("palette")) palette(o.optString("palette"));
            JSONArray array = o.optJSONArray("colors");
            if (array != null) {
                String[] colors = new String[array.length()];
                for (int i = 0; i < colors.length; i++) colors[i] = array.optString(i);
                colors(colors);
            }
            animation = o.optString("animation", animation).trim();
            if (o.has("speed")) speed(o.optString("speed"));
            dim = clamp(o.optInt("dim", dim), 0, 80);
            grain = o.optBoolean("grain", grain);
            eco = o.optBoolean("eco", eco);
            return this;
        }

        private void origin(String value) {
            String v = value.trim().toLowerCase(Locale.ROOT).replace(' ', '-');
            originX = v.contains("left") ? 0f : v.contains("right") ? 1f : 0.5f;
            originY = v.contains("top") ? 0f : v.contains("bottom") ? 1f : 0.5f;
        }

        private void palette(String name) {
            for (int i = 0; i < PALETTE_NAMES.length; i++) {
                if (PALETTE_NAMES[i].equalsIgnoreCase(name.trim())) {
                    colors = PALETTES[i];
                    paletteIndex = i;
                }
            }
        }

        private void colors(String[] values) {
            int[] parsed = new int[values.length];
            int n = 0;
            for (String v : values) {
                try {
                    parsed[n++] = Color.parseColor(v.trim()) | 0xFF000000;
                } catch (IllegalArgumentException ignored) {
                    // a colour that does not parse is left out
                }
            }
            if (n >= 2) {
                paletteIndex = -1;
                colors = new int[n];
                System.arraycopy(parsed, 0, colors, 0, n);
            }
        }

        /** The light appearance: a named palette becomes its light twin (Nacre for Night...); own colours are kept. */
        void lighten() {
            if (paletteIndex >= 0) colors = LIGHT_PALETTES[paletteIndex];
            if (colourIndex >= 0) colors = new int[] {LIGHT_COLOURS[colourIndex], LIGHT_COLOURS[colourIndex]};
        }

        /** The Wallpaper page's choice (WallpaperActivity): colour, gradient or animation, from its saved indexes. */
        void choose(String style, SharedPreferences p) {
            type = style;
            paletteIndex = pick(p, "bg_palette", PALETTES.length, 0);
            colors = PALETTES[paletteIndex];
            if ("color".equals(style)) {
                colourIndex = pick(p, "bg_colour", COLOURS.length, 0);
                colors = new int[] {COLOURS[colourIndex], COLOURS[colourIndex]};
                paletteIndex = -1;
            }
            shape = SHAPES[pick(p, "bg_shape", SHAPES.length, 0)];
            angle = ANGLES[pick(p, "bg_angle", ANGLES.length, 0)];
            animation = ANIMATIONS[pick(p, "bg_animation", ANIMATIONS.length, 0)];
            speed = SPEEDS[pick(p, "bg_speed", SPEEDS.length, 1)];
            dim = pick(p, "bg_dim", 4, 0) * 20;
            grain = p.getBoolean("bg_grain", true);
        }

        static int pick(SharedPreferences p, String key, int count, int fallback) {
            int v = p.getInt(key, fallback);
            return v >= 0 && v < count ? v : fallback;
        }

        private void speed(String value) {
            switch (value.trim()) {
                case "slow": speed = 0.5f; break;
                case "fast": speed = 1.8f; break;
                case "normal": speed = 1f; break;
                default:
                    try {
                        speed = Math.max(0.1f, Math.min(4f, Float.parseFloat(value)));
                    } catch (NumberFormatException ignored) {
                        // keep the speed
                    }
            }
        }
    }

    static final String[] PALETTE_NAMES = {"night", "lagoon", "peach", "mint", "ember", "slate", "lilac"};
    static final int[][] PALETTES = {
            {0xFF0B0A1A, 0xFF3A1C71, 0xFFD76D77, 0xFFFFAF7B},
            {0xFF06161F, 0xFF1F5F6B, 0xFF3AD1C6, 0xFFA8F0D8},
            {0xFF2A1030, 0xFFFF7EB3, 0xFFFFC29A, 0xFFB388FF},
            {0xFF0D241F, 0xFF2F9E86, 0xFFD4FC79, 0xFF43C6AC},
            {0xFF160505, 0xFF8A1C1C, 0xFFFF9A3C, 0xFFFFD27A},
            {0xFF0D0F12, 0xFF222A33, 0xFF5A6B7D, 0xFF9FB3C8},
            {0xFF1B1433, 0xFF8E7CC3, 0xFFF7B7D2, 0xFFC9A7FF},
    };
    /** The Wallpaper page's choices, in the order its rows go through them. */
    static final String[] STYLES = {"photo", "color", "gradient", "animated"};
    static final String[] SHAPES = {"linear", "radial", "conic"};
    static final int[] ANGLES = {135, 180, 90, 45};
    static final String[] ANIMATIONS = {"aurora", "breathe", "plasma", "particles", "dots", "mosaic", "ascii"};
    static final float[] SPEEDS = {0.5f, 1f, 1.8f};
    /** Midnight, graphite, plum, forest, ocean, sand; and their light twins. */
    static final int[] COLOURS = {0xFF0D1020, 0xFF1C1C1F, 0xFF2A1630, 0xFF0F2420, 0xFF0B2236, 0xFF3A3128};
    static final int[] LIGHT_COLOURS = {0xFFE6E8F2, 0xFFF2F1EE, 0xFFF3E9F2, 0xFFE8F2EC, 0xFFE3EEF8, 0xFFF4ECE1};
    /** The palettes' light twins, in the same order: nacre, glacier, blush, dew, sand, mist, lavender. */
    static final int[][] LIGHT_PALETTES = {
            {0xFFF7F4FF, 0xFFD9C8FF, 0xFFFFC9D6, 0xFFFFE3CC},
            {0xFFEFFBFC, 0xFFA8E6E8, 0xFF7FD3CF, 0xFFD6F5EC},
            {0xFFFFF4F0, 0xFFFFC2D6, 0xFFFFD9BD, 0xFFDCCBFF},
            {0xFFF2FBF6, 0xFFA9E3CF, 0xFFE4F7B5, 0xFFB5E8DD},
            {0xFFFFF5E8, 0xFFFFC9A0, 0xFFF4AE7A, 0xFFFFE2B8},
            {0xFFF5F7FA, 0xFFD5DDE8, 0xFFB9C6D6, 0xFFE6ECF3},
            {0xFFF8F5FF, 0xFFD8CCFF, 0xFFFFD1E6, 0xFFE8DBFF},
    };

    private static final int SMALL_W = 480;
    private static final int SMALL_H = 270;
    private static final String RAMP = " .:-=+*%#@";

    private Spec spec = new Spec();
    private boolean still;
    private boolean running;
    private long start = SystemClock.uptimeMillis();

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint overlay = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private final RectF cell = new RectF();
    private final Rect screen = new Rect();
    private Shader base, alternate, grainShader, textShader, wheel;
    private PorterDuffColorFilter[] tints;
    private Bitmap small;
    private Canvas smallCanvas;
    private Shader[] blobs;
    private Bitmap sprite;
    private float[] seeds;
    private char[] line;

    public Backdrop(Context context) {
        super(context);
    }

    public Backdrop(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    /** Full-screen and opaque at the bottom of Home: never drawn through an offscreen layer. */
    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }

    /** Applies config and theme; reducedMotion freezes an animation on its first frame. */
    void setSpec(Spec next, boolean reducedMotion) {
        spec = next;
        still = reducedMotion || next.eco || lowRam(getContext());
        setVisibility(next.on() ? VISIBLE : GONE);
        start = SystemClock.uptimeMillis();
        rebuild();
        invalidate();
    }

    /** Home on screen (onStart) or covered (onStop); an animation only runs in between. */
    void setRunning(boolean on) {
        if (running == on) return;
        running = on;
        if (on) invalidate();
    }

    private static boolean lowRam(Context context) {
        ActivityManager am = context.getSystemService(ActivityManager.class);
        if (am == null) return false;
        if (am.isLowRamDevice()) return true;
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(info);
        return info.totalMem > 0 && info.totalMem < 1_500_000_000L;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        rebuild();
    }

    private void rebuild() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0 || !spec.on()) return;
        screen.set(0, 0, w, h);
        int[] c = spec.colors;
        base = "color".equals(spec.type) ? null : gradient(w, h, c);
        alternate = gradient(w, h, rotate(c));
        grainShader = spec.grain ? new BitmapShader(noise(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) : null;
        small = null;
        blobs = null;
        sprite = null;
        if (!"animated".equals(spec.type)) return;
        switch (spec.animation) {
            case "aurora":
            case "plasma":
                small = Bitmap.createBitmap(SMALL_W, SMALL_H, Bitmap.Config.ARGB_8888);
                smallCanvas = new Canvas(small);
                blobs = new Shader[4];
                for (int i = 0; i < blobs.length; i++) {
                    int color = c[1 + i % (c.length - 1)];
                    blobs[i] = new RadialGradient(0, 0, SMALL_W * (0.42f - i * 0.05f),
                            new int[] {color, color & 0x00FFFFFF}, null, Shader.TileMode.CLAMP);
                }
                int[] ring = {c[1], c[2 % c.length], c[3 % c.length], c[1]};
                wheel = new SweepGradient(SMALL_W / 2f, SMALL_H / 2f, ring, null);
                break;
            case "particles":
                sprite = glowSprite();
                seeds = randoms(40 * 4, 7);
                tints = new PorterDuffColorFilter[] {
                        new PorterDuffColorFilter(c[2 % c.length], PorterDuff.Mode.SRC_IN),
                        new PorterDuffColorFilter(c[3 % c.length], PorterDuff.Mode.SRC_IN)};
                break;
            case "mosaic":
                seeds = randoms(16 * 9, 11);
                break;
            case "ascii":
                overlay.setTypeface(Typeface.MONOSPACE);
                overlay.setFakeBoldText(true);
                overlay.setTextSize(h / 24f / 1.08f);
                line = new char[Math.max(1, (int) (w / overlay.measureText("M")))];
                textShader = new LinearGradient(0, 0, w, h, slice(c, 1), null, Shader.TileMode.CLAMP);
                break;
            default:
                break;
        }
    }

    /** CSS-like gradients: angle 0 points up and turns clockwise; radial and conic grow from the origin. */
    private Shader gradient(int w, int h, int[] c) {
        float cx = spec.originX * w, cy = spec.originY * h;
        switch (spec.shape) {
            case "radial": {
                float r = (float) Math.max(Math.max(Math.hypot(cx, cy), Math.hypot(w - cx, cy)),
                        Math.max(Math.hypot(cx, h - cy), Math.hypot(w - cx, h - cy)));
                return new RadialGradient(cx, cy, Math.max(1f, r), reverse(c), null, Shader.TileMode.CLAMP);
            }
            case "conic": {
                int[] ring = new int[c.length + 1];
                System.arraycopy(c, 0, ring, 0, c.length);
                ring[c.length] = c[0];
                SweepGradient sweep = new SweepGradient(cx, cy, ring, null);
                matrix.setRotate(spec.angle - 90, cx, cy);
                sweep.setLocalMatrix(matrix);
                return sweep;
            }
            default: {
                double a = Math.toRadians(spec.angle);
                float dx = (float) Math.sin(a), dy = (float) -Math.cos(a);
                float half = Math.abs(w / 2f * dx) + Math.abs(h / 2f * dy);
                return new LinearGradient(w / 2f - dx * half, h / 2f - dy * half, w / 2f + dx * half,
                        h / 2f + dy * half, c, null, Shader.TileMode.CLAMP);
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!spec.on() || getWidth() == 0) return;
        float t = still ? 0f : (SystemClock.uptimeMillis() - start) / 1000f * spec.speed;
        int frameMs = 0;
        fillBase(canvas);
        if ("animated".equals(spec.type)) {
            switch (spec.animation) {
                case "breathe":
                    paint.setShader(alternate);
                    paint.setAlpha(Math.round(255 * (0.5f + 0.5f * (float) Math.sin(t * 0.45f))));
                    canvas.drawRect(screen, paint);
                    paint.setAlpha(255);
                    frameMs = 50;
                    break;
                case "aurora":
                case "plasma":
                    drawSoft(canvas, t, "plasma".equals(spec.animation));
                    frameMs = 42;
                    break;
                case "mosaic":
                    drawMosaic(canvas, t);
                    frameMs = 66;
                    break;
                case "ascii":
                    drawAscii(canvas, t);
                    frameMs = 140;
                    break;
                case "particles":
                    drawParticles(canvas, t);
                    frameMs = 33;
                    break;
                case "dots":
                    drawDots(canvas, t);
                    frameMs = 50;
                    break;
                default:
                    break;
            }
        }
        paint.setShader(null);
        if (spec.dim > 0) canvas.drawColor(Color.argb(Math.round(spec.dim * 2.55f), 0, 0, 0));
        if (grainShader != null) {
            overlay.setShader(grainShader);
            overlay.setAlpha(18);
            canvas.drawRect(screen, overlay);
            overlay.setShader(null);
            overlay.setAlpha(255);
        }
        if (frameMs > 0 && running && !still) postInvalidateDelayed(frameMs);
    }

    private void fillBase(Canvas canvas) {
        if (base == null) {
            canvas.drawColor(spec.colors[0]);
            return;
        }
        paint.setShader(base);
        canvas.drawRect(screen, paint);
        paint.setShader(null);
    }

    /** Aurora: four soft blobs drifting over the darkest colour. Plasma: a turning colour wheel under two of them. */
    private void drawSoft(Canvas canvas, float t, boolean plasma) {
        int[] c = spec.colors;
        Paint p = paint;
        if (plasma) {
            matrix.setRotate(t * 9f, SMALL_W / 2f, SMALL_H / 2f);
            wheel.setLocalMatrix(matrix);
            p.setShader(wheel);
            smallCanvas.drawPaint(p);
        } else {
            smallCanvas.drawColor(c[0]);
        }
        int count = plasma ? 2 : blobs.length;
        for (int i = 0; i < count; i++) {
            float x = SMALL_W * (0.25f + 0.5f * (0.5f + 0.5f * (float) Math.sin(t * (0.09f + i * 0.03f) + i * 1.7f)));
            float y = SMALL_H * (0.2f + 0.6f * (0.5f + 0.5f * (float) Math.cos(t * (0.07f + i * 0.025f) + i * 2.3f)));
            matrix.setTranslate(x, y);
            blobs[i].setLocalMatrix(matrix);
            p.setShader(blobs[i]);
            smallCanvas.drawPaint(p);
        }
        p.setShader(null);
        canvas.drawBitmap(small, null, screen, p);
    }

    /** A 16x9 wall of glass bricks; one at a time lights up and fades. */
    private void drawMosaic(Canvas canvas, float t) {
        int cols = 16, rows = 9;
        float gap = getWidth() * 0.0045f;
        float cw = (getWidth() - gap) / cols, ch = (getHeight() - gap) / rows;
        int lit = (int) (seeds[(int) (t / 1.5f) % seeds.length] * cols * rows);
        float glow = (float) Math.sin(Math.PI * ((t / 1.5f) % 1f));
        overlay.setColor(Color.WHITE);
        for (int i = 0; i < cols * rows; i++) {
            float a = 0.03f + seeds[i] * 0.1f + (i == lit ? glow * 0.3f : 0f);
            overlay.setAlpha(Math.round(255 * a));
            float x = gap + (i % cols) * cw, y = gap + (i / cols) * ch;
            cell.set(x, y, x + cw - gap, y + ch - gap);
            canvas.drawRoundRect(cell, gap, gap, overlay);
        }
        overlay.setAlpha(255);
    }

    /** Waves of characters, coloured by the palette's gradient. */
    private void drawAscii(Canvas canvas, float t) {
        overlay.setShader(textShader);
        float lineHeight = getHeight() / 24f;
        for (int y = 0; y < 24; y++) {
            for (int x = 0; x < line.length; x++) {
                double v = Math.sin(x * 0.16 + t) + Math.sin(y * 0.27 - t * 0.8) + Math.sin((x + y) * 0.1 + t * 0.5);
                int k = (int) ((v + 3) / 6 * RAMP.length());
                line[x] = RAMP.charAt(Math.max(0, Math.min(RAMP.length() - 1, k)));
            }
            canvas.drawText(line, 0, line.length, 0, (y + 0.8f) * lineHeight, overlay);
        }
        overlay.setShader(null);
    }

    /** Forty soft lights drifting down and sideways, like fireflies or petals. */
    private void drawParticles(Canvas canvas, float t) {
        int w = getWidth(), h = getHeight();
        for (int i = 0; i < 40; i++) {
            float sx = seeds[i * 4], sv = seeds[i * 4 + 1], ss = seeds[i * 4 + 2], sp = seeds[i * 4 + 3];
            float travel = (t / (9f + sv * 10f) + sp) % 1f;
            float x = w * sx + (float) Math.sin(t * 0.6f + i) * w * 0.03f;
            float y = -0.06f * h + travel * 1.12f * h;
            float r = w * (0.004f + ss * 0.009f);
            cell.set(x - r * 2, y - r * 2, x + r * 2, y + r * 2);
            paint.setColorFilter(tints[i % 3 == 0 ? 1 : 0]);
            canvas.drawBitmap(sprite, null, cell, paint);
        }
        paint.setColorFilter(null);
    }

    /** A 24x14 grid of points with a wave running diagonally through it. */
    private void drawDots(Canvas canvas, float t) {
        int cols = 24, rows = 14;
        float left = getWidth() * 0.03f, top = getHeight() * 0.04f;
        float cw = (getWidth() - 2 * left) / cols, ch = (getHeight() - 2 * top) / rows;
        float base = getWidth() * 0.0035f;
        overlay.setColor(spec.colors[2 % spec.colors.length]);
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                float phase = 0.5f + 0.5f * (float) Math.sin(t * Math.PI / 2 - (x + y) * 0.14f);
                overlay.setAlpha(Math.round(255 * (0.35f + 0.65f * phase)));
                canvas.drawCircle(left + (x + 0.5f) * cw, top + (y + 0.5f) * ch, base * (0.6f + 1.1f * phase), overlay);
            }
        }
        overlay.setAlpha(255);
    }

    private static Bitmap noise() {
        Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        Random r = new Random(5);
        int[] px = new int[96 * 96];
        for (int i = 0; i < px.length; i++) {
            int v = r.nextInt(256);
            px[i] = Color.argb(255, v, v, v);
        }
        b.setPixels(px, 0, 96, 0, 0, 96, 96);
        return b;
    }

    private static Bitmap glowSprite() {
        Bitmap b = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(24, 24, 24, new int[] {0xFFFFFFFF, 0x66FFFFFF, 0x00FFFFFF},
                new float[] {0f, 0.3f, 1f}, Shader.TileMode.CLAMP));
        new Canvas(b).drawCircle(24, 24, 24, p);
        return b;
    }

    private static float[] randoms(int n, long seed) {
        Random r = new Random(seed);
        float[] out = new float[n];
        for (int i = 0; i < n; i++) out[i] = r.nextFloat();
        return out;
    }

    private static int[] reverse(int[] c) {
        int[] out = new int[c.length];
        for (int i = 0; i < c.length; i++) out[i] = c[c.length - 1 - i];
        return out;
    }

    private static int[] rotate(int[] c) {
        int[] out = new int[c.length];
        for (int i = 0; i < c.length; i++) out[i] = c[(i + 2) % c.length];
        return out;
    }

    private static int[] slice(int[] c, int from) {
        if (c.length - from < 2) return c;
        int[] out = new int[c.length - from];
        System.arraycopy(c, from, out, 0, out.length);
        return out;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
