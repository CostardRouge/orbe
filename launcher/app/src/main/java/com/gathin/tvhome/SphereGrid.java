package com.gathin.tvhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * home_layout spheres: Home's apps as round spheres in staggered rows, after visionOS's Home View. The grid's own
 * list (order, hidden apps, dock first) is reused; only the drawing and the D-pad change. Each sphere is the app's
 * adaptive icon (its background and foreground layers, the glyph moved to the middle), or its old icon or banner on a
 * disc of its main colour. Discs are drawn once into small bitmaps; the shadow and the gloss are one bitmap each,
 * shared by every sphere.
 *
 * Left and Right follow a row, Up and Down go to the nearest sphere of the next row; Left at a row's start leaves for
 * the sidebar, Right at its end turns the page, Up from the first row reaches the top buttons. Hold OK for the app menu,
 * whose Move picks the sphere up: the same keys then carry it, past the page's edge too, while the others make room;
 * OK puts it down and Back takes it back to where it was.
 */
final class SphereGrid extends View {
    interface Listener {
        void onSphereOpen(int position);
        void onSphereLongPress(int position, View anchor);
        /** The owner moved a sphere: every movable app's key in the new order. */
        void onSpheresMoved(List<String> keys);
        /** The sidebar: 0 apps, 1 sources, 2 Home settings. */
        void onSidebar(int item, View anchor);
    }

    // airy, standard, dense: rows per page, diameter and gap in dp.
    static final int[][] ROWS = {{5, 4, 5}, {6, 5, 6}, {7, 6, 7, 6}};
    private static final int[] DIAMETER = {87, 75, 63};
    private static final int[] GAP = {47, 38, 30};
    /** Room for the page dots at the bottom; the spheres and the sidebar centre on what is left above. */
    private static final int DOTS = 28;
    /** Room above the first row for a sphere that rises, focused or carried; the spheres don't centre on it. */
    private static final int HEAD = 16;

    private final float density;
    private final int[] rows;
    private final int d, gap, perPage, labelRoom, rowGap;
    private final boolean light, darkIcons, namesOnFocus, reducedMotion;
    /** The sidebar's items; the last one chosen is where Left from the spheres and Back from its page land. */
    private TextView[] bar;
    private static int lastItem;
    private final Listener listener;
    private final View anchor;
    private final String hint;
    private final List<AppAdapter.Entry> entries = new ArrayList<>();
    private final List<Integer> positions = new ArrayList<>();
    private final List<Bitmap[]> layers = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap shadow, gloss;
    private int focus, previous = -1, page;
    private float progress = 1f;
    private ValueAnimator animator;
    /** The focused sphere is being carried (Move in its menu), from this index; -1 when none is. */
    private int carriedFrom = -1;
    /** Where each sphere glides from while others make room: its distance from its place, times slide (1 to 0). */
    private float[] slideX = new float[0], slideY = new float[0];
    private float slide;
    private ValueAnimator slider;

    SphereGrid(Context context, String density, boolean light, boolean darkIcons, boolean namesOnFocus,
               boolean reducedMotion, Listener listener, View anchor) {
        super(context);
        this.density = getResources().getDisplayMetrics().density;
        int k = "standard".equals(density) ? 1 : "dense".equals(density) ? 2 : 0;
        rows = ROWS[k];
        d = px(DIAMETER[k]);
        gap = px(GAP[k]);
        int n = 0;
        for (int r : rows) n += r;
        perPage = n;
        labelRoom = px(26);
        rowGap = px(k == 2 ? 8 : 12);
        this.light = light;
        this.darkIcons = darkIcons && !light;
        this.namesOnFocus = namesOnFocus;
        this.reducedMotion = reducedMotion;
        this.listener = listener;
        this.anchor = anchor;
        hint = context.getString(R.string.sphere_move_hint);
        setFocusable(true);
        label.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, k == 2 ? 10 : 11, getResources().getDisplayMetrics()));
        label.setTypeface(UiFont.get(context, R.string.font_medium));
        label.setTextAlign(Paint.Align.CENTER);
    }

    private int px(float dp) {
        return Math.round(dp * density);
    }

    /**
     * The grid's apps (positions in the adapter), without its empty dock slots. A module card stays: it stands in for
     * its app's tile, so leaving it out would take the app off Home once its card was accepted.
     */
    void setEntries(AppAdapter adapter) {
        String key = focus < entries.size() ? key(focus) : null;
        int slot = focus;
        carriedFrom = -1;
        stopSlide();
        entries.clear();
        positions.clear();
        // A sphere never drawn (another page) has no layers yet: an app installed meanwhile must not crash Home.
        for (Bitmap[] b : layers) if (b != null) for (Bitmap bitmap : b) if (bitmap != null) bitmap.recycle();
        layers.clear();
        for (int i = 0; i < adapter.appCount(); i++) {
            AppAdapter.Entry e = adapter.entryAt(i);
            if (e == null || e.kind == AppAdapter.Entry.EMPTY) continue;
            entries.add(e);
            positions.add(i);
            layers.add(null);
        }
        // Its app is gone (hidden, uninstalled): the focus stays in the same place, on the app that took it.
        focus = Math.max(0, Math.min(slot, entries.size() - 1));
        for (int i = 0; key != null && i < entries.size(); i++) if (key.equals(key(i))) focus = i;
        page = focus / perPage;
        previous = -1;
        invalidate();
    }

    private String key(int index) {
        return entries.get(index).component.flattenToShortString();
    }

    int diameter() {
        return d;
    }

    // ---- layout --------------------------------------------------------------------------------

    static final int LEFT = 0, UP = 1, RIGHT = 2, DOWN = 3;

    /**
     * Where an arrow leads from a sphere, on pages of staggered rows centred on each other: the index there, the
     * same one when there is nothing further that way, or -1 to leave the spheres (Left at the first page's edge,
     * Up from the first row). Left and Right turn the page at a row's ends and stay on the row.
     */
    static int next(int[] rows, int count, int from, int direction) {
        int perPage = 0;
        for (int n : rows) perPage += n;
        int page = from / perPage, c = from % perPage, r = 0;
        while (r < rows.length - 1 && c >= rows[r]) c -= rows[r++];
        int start = from - c;
        switch (direction) {
            case LEFT:
                if (c > 0) return from - 1;
                return page == 0 ? -1 : start - perPage + rows[r] - 1;
            case RIGHT:
                if (c < rows[r] - 1 && from + 1 < count) return from + 1;
                return (page + 1) * perPage < count ? Math.min(count - 1, start + perPage) : from;
            default:
                int to = r + (direction == DOWN ? 1 : -1);
                if (to < 0) return -1;
                if (to >= rows.length) return from;
                int first = direction == DOWN ? start + rows[r] : start - rows[to];
                int there = Math.min(rows[to], count - first);
                if (there <= 0) return from;
                // Twice the distance from the middle, in spheres: whole numbers, and the first of two equals wins.
                int x = 2 * c - (rows[r] - 1), best = 0;
                for (int i = 1; i < there; i++) {
                    if (Math.abs(2 * i - (rows[to] - 1) - x) < Math.abs(2 * best - (rows[to] - 1) - x)) best = i;
                }
                return first + best;
        }
    }

    /** Row and column of an index on its page. */
    private int[] cell(int index) {
        int i = index % perPage, r = 0;
        while (r < rows.length - 1 && i >= rows[r]) i -= rows[r++];
        return new int[] {r, i};
    }

    private float centerX(int row, int col) {
        // The rows keep their full width even when short, so the stagger stays half a sphere.
        float w = rows[row] * d + (rows[row] - 1) * gap;
        return getWidth() / 2f - w / 2f + col * (d + gap) + d / 2f;
    }

    private float centerY(int row) {
        float block = rows.length * (d + labelRoom) + (rows.length - 1) * rowGap;
        float top = (HEAD * density + getHeight() - DOTS * density - block) / 2f;
        return top + row * (d + labelRoom + rowGap) + d / 2f;
    }

    // ---- keys ----------------------------------------------------------------------------------

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (entries.isEmpty()) return super.onKeyDown(keyCode, event);
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                return arrow(LEFT);
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return arrow(RIGHT);
            case KeyEvent.KEYCODE_DPAD_UP:
                return arrow(UP);
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return arrow(DOWN);
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                event.startTracking();
                return true;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
                if (!carrying()) return super.onKeyDown(keyCode, event);
                event.startTracking();
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    private boolean arrow(int direction) {
        int to = next(rows, carrying() ? movable() : entries.size(), focus, direction);
        if (carrying()) {
            // Nothing to leave for with a sphere in hand.
            if (to >= 0 && to != focus) shift(focus, to);
            return true;
        }
        return to >= 0 && move(to);
    }

    @Override
    public boolean onKeyLongPress(int keyCode, KeyEvent event) {
        if (keyCode != KeyEvent.KEYCODE_DPAD_CENTER && keyCode != KeyEvent.KEYCODE_ENTER) return false;
        // Held or not, OK puts the carried sphere down when it is let go.
        if (carrying() || entries.isEmpty()) return false;
        placeAnchor();
        listener.onSphereLongPress(positions.get(focus), anchor);
        return true;
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if ((keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) && !entries.isEmpty()) {
            if (!event.isTracking() || event.isCanceled()) return true;
            if (carrying()) putDown();
            else listener.onSphereOpen(positions.get(focus));
            return true;
        }
        if ((keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) && carrying()) {
            if (!event.isTracking() || event.isCanceled()) return true;
            int from = carriedFrom;
            carriedFrom = -1;
            if (from != focus) shift(focus, from);
            invalidate();
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    /** The menu hangs under the focused sphere: the anchor view is moved there. */
    private void placeAnchor() {
        int[] rc = cell(focus);
        anchor.setTranslationX(getLeft() + centerX(rc[0], rc[1]) - d / 2f);
        anchor.setTranslationY(getTop() + centerY(rc[0]) + d / 2f);
    }

    private boolean move(int to) {
        if (to == focus || to < 0 || to >= entries.size()) return true;
        previous = focus;
        focus = to;
        page = to / perPage;
        if (animator != null) animator.cancel();
        if (reducedMotion) {
            progress = 1f;
            invalidate();
            return true;
        }
        animator = ValueAnimator.ofFloat(0f, 1f).setDuration(420);
        animator.setInterpolator(new OvershootInterpolator(1.4f));
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
        return true;
    }

    // ---- moving a sphere -----------------------------------------------------------------------

    boolean carrying() {
        return carriedFrom >= 0;
    }

    /** Spheres that can move: all but the "Default home" tile, which always stays last. */
    private int movable() {
        int n = entries.size();
        return n > 0 && entries.get(n - 1).kind == AppAdapter.Entry.HOME_SETTINGS ? n - 1 : n;
    }

    /** Whether the sphere under the focus has somewhere to go. */
    boolean canMove() {
        return focus < movable() && movable() > 1;
    }

    boolean isFirst() {
        return focus == 0;
    }

    /** Move in the menu: the focused sphere is picked up, and the arrows carry it. */
    void pickUp() {
        if (!canMove()) return;
        carriedFrom = focus;
        previous = -1;
        if (animator != null) animator.cancel();
        progress = 1f;
        requestFocus();
        invalidate();
    }

    /** The carried sphere stays where it is now; the new order is handed over when it changed. */
    void putDown() {
        if (!carrying()) return;
        boolean moved = carriedFrom != focus;
        carriedFrom = -1;
        invalidate();
        if (moved) listener.onSpheresMoved(keys());
    }

    /** The focused sphere becomes the first page's first one. */
    void moveToFirst() {
        if (!canMove() || focus == 0) return;
        shift(focus, 0);
        listener.onSpheresMoved(keys());
    }

    private List<String> keys() {
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < movable(); i++) if (!keys.contains(key(i))) keys.add(key(i));
        return keys;
    }

    /** The grid's list now has this order too: where each sphere's app is in it. */
    void follow(AppAdapter adapter) {
        for (int i = 0; i < entries.size(); i++) positions.set(i, adapter.positionOf(key(i)));
    }

    /** Takes one sphere to another place, with the focus; those in between make room and glide to their new place. */
    private void shift(int from, int to) {
        int n = entries.size(), shown = page;
        float[] x = new float[n], y = new float[n];
        for (int i = 0; i < n; i++) {
            int[] rc = cell(i);
            x[i] = centerX(rc[0], rc[1]) + offset(slideX, i);
            y[i] = centerY(rc[0]) + offset(slideY, i);
        }
        entries.add(to, entries.remove(from));
        positions.add(to, positions.remove(from));
        layers.add(to, layers.remove(from));
        previous = -1;
        focus = to;
        page = to / perPage;
        stopSlide();
        if (reducedMotion) {
            invalidate();
            return;
        }
        slideX = new float[n];
        slideY = new float[n];
        for (int i = page * perPage; i < Math.min(n, (page + 1) * perPage); i++) {
            int old = i == to ? from : from < to && i >= from && i < to ? i + 1 : from > to && i > to && i <= from ? i - 1 : i;
            int[] rc = cell(i);
            if (page == shown && old / perPage == page) {
                slideX[i] = x[old] - centerX(rc[0], rc[1]);
                slideY[i] = y[old] - centerY(rc[0]);
            } else if (i == to) {
                // It comes in from the side of the page it left.
                slideX[i] = (from < to ? -1 : 1) * (d + gap) / 2f;
            }
        }
        slide = 1f;
        slider = ValueAnimator.ofFloat(1f, 0f).setDuration(240);
        slider.setInterpolator(new DecelerateInterpolator(1.8f));
        slider.addUpdateListener(a -> {
            slide = (float) a.getAnimatedValue();
            invalidate();
        });
        slider.start();
    }

    private float offset(float[] from, int i) {
        return i < from.length ? from[i] * slide : 0f;
    }

    private void stopSlide() {
        if (slider != null) slider.cancel();
        slide = 0f;
    }

    @Override
    protected void onFocusChanged(boolean gained, int direction, Rect previouslyFocused) {
        super.onFocusChanged(gained, direction, previouslyFocused);
        if (!gained) putDown();
        invalidate();
    }

    // ---- drawing -------------------------------------------------------------------------------

    @Override
    protected void onDraw(Canvas canvas) {
        if (entries.isEmpty()) return;
        if (shadow == null) makeShared();
        boolean focused = hasFocus();
        int first = page * perPage, last = Math.min(entries.size(), first + perPage);
        for (int i = first; i < last; i++) {
            if (focused && (i == focus || i == previous)) continue;
            drawSphere(canvas, i, 0f);
        }
        if (focused && previous >= first && previous < last) drawSphere(canvas, previous, 1f - Math.min(1f, progress));
        if (focused) drawSphere(canvas, focus, progress);
        else if (focus >= first && focus < last) drawSphere(canvas, focus, 0f);
        int pages = (entries.size() + perPage - 1) / perPage;
        if (pages > 1) {
            float y = getHeight() - px(14), w = px(7), on = px(18), space = px(9);
            float total = (pages - 1) * (w + space) + on;
            float x = (getWidth() - total - (carrying() ? px(16) + label.measureText(hint) : 0)) / 2f;
            paint.setShader(null);
            for (int p = 0; p < pages; p++) {
                paint.setColor(p == page ? (light ? Appearance.INK : Color.WHITE) : (light ? 0x40000000 : 0x66FFFFFF));
                float wide = p == page ? on : w;
                canvas.drawRoundRect(x, y - w / 2, x + wide, y + w / 2, w / 2, w / 2, paint);
                x += wide + space;
            }
            if (carrying()) drawHint(canvas, x - space + px(16) + label.measureText(hint) / 2f);
        } else if (carrying()) {
            drawHint(canvas, getWidth() / 2f);
        }
    }

    /** The keys while a sphere is carried, on the page dots' line. */
    private void drawHint(Canvas canvas, float cx) {
        label.setFakeBoldText(false);
        label.setColor(light ? 0xD9000000 : 0xE6FFFFFF);
        label.setShadowLayer(px(3), 0, px(1), light ? 0xB3FFFFFF : 0x8C000000);
        canvas.drawText(hint, cx, getHeight() - px(14) - (label.ascent() + label.descent()) / 2f, label);
    }

    /** One sphere; lift is its focus, 0 at rest to 1 focused (beyond 1 while the overshoot plays). */
    private void drawSphere(Canvas canvas, int i, float lift) {
        int[] rc = cell(i);
        // Carried, a sphere rises higher and the others step back, so the eye follows the one that moves.
        boolean carried = carrying() && i == focus;
        float dim = carrying() && !carried ? 0.55f : 1f;
        float dx = offset(slideX, i), dy = offset(slideY, i);
        float cx = centerX(rc[0], rc[1]) + dx, cy = centerY(rc[0]) + dy - px(carried ? 9 : 5) * lift;
        float s = 1f + (carried ? 0.22f : 0.14f) * lift;
        Bitmap[] b = layers.get(i);
        if (b == null) layers.set(i, b = makeLayers(entries.get(i)));
        canvas.save();
        canvas.scale(s, s, cx, cy);
        paint.setShader(null);
        paint.setColor(Color.WHITE);
        paint.setAlpha(Math.round(255 * dim * Math.min(1f, 0.7f + 0.3f * lift)));
        float pad = (shadow.getWidth() - d) / 2f;
        canvas.drawBitmap(shadow, cx - d / 2f - pad, cy - d / 2f - pad + px(4) + px(4) * lift, paint);
        paint.setAlpha(Math.round(255 * dim));
        canvas.drawBitmap(b[0], cx - d / 2f, cy - d / 2f, paint);
        if (b[1] != null) {
            canvas.drawBitmap(b[1], cx - d / 2f, cy - d / 2f, paint);
        }
        canvas.drawBitmap(gloss, cx - d / 2f, cy - d / 2f, paint);
        if (lift > 0.01f) {
            // Focus: a soft halo around the sphere.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(px(2.5f));
            paint.setColor(carried ? (light ? Appearance.INK : Color.WHITE) : light ? 0xB3FFFFFF : 0x29FFFFFF);
            paint.setAlpha(Math.round(Math.min(1f, lift) * Color.alpha(paint.getColor())));
            canvas.drawCircle(cx, cy, d / 2f + px(2.5f), paint);
            paint.setStyle(Paint.Style.FILL);
        }
        canvas.restore();
        boolean on = i == focus && hasFocus();
        if (namesOnFocus && !on) return;
        label.setColor(light ? (on ? 0xFF000000 : 0xBF000000) : (on ? Color.WHITE : 0xD1FFFFFF));
        label.setShadowLayer(px(3), 0, px(1), light ? 0xB3FFFFFF : 0x8C000000);
        if (dim < 1f) label.setAlpha(Math.round(label.getAlpha() * dim));
        label.setFakeBoldText(on);
        CharSequence text = TextUtils.ellipsize(entries.get(i).label, label, d + gap * 0.8f, TextUtils.TruncateAt.END);
        canvas.drawText(text, 0, text.length(), cx,
                centerY(rc[0]) + dy + d / 2f + px(10) * (1 + 0.14f * lift) + label.getTextSize(), label);
    }

    /** The shadow under every sphere and the gloss over it: a highlight from the top and a fine bright rim. */
    private void makeShared() {
        int pad = px(14);
        shadow = Bitmap.createBitmap(d + 2 * pad, d + 2 * pad, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(light ? 0x332A3550 : 0x66000000);
        p.setShadowLayer(px(10), 0, 0, light ? 0x402A3550 : 0x8C000000);
        new Canvas(shadow).drawCircle(pad + d / 2f, pad + d / 2f, d / 2f - px(2), p);
        gloss = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(gloss);
        p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(d / 2f, -d * 0.1f, d * 0.75f, new int[] {0x80FFFFFF, 0x14FFFFFF, 0x00FFFFFF},
                new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(d / 2f, d / 2f, d / 2f, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, density));
        p.setShader(new LinearGradient(0, 0, 0, d, 0x80FFFFFF, 0x26FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(d / 2f, d / 2f, d / 2f - density / 2f, p);
    }

    /** {disc, foreground}: an adaptive icon's two layers, or a disc of the icon's colour with the icon on it. */
    private Bitmap[] makeLayers(AppAdapter.Entry e) {
        // The app's own icon first, round by nature; the TV banner only when it has none.
        Drawable icon = e.icon != null ? e.icon : appIcon(e.pkg);
        if (icon instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable adaptive = (AdaptiveIconDrawable) icon;
            Bitmap disc = darkIcons || adaptive.getBackground() == null ? plainDisc(0xFF2A2A2E)
                    : masked(adaptive.getBackground(), -d / 4, d * 3 / 2, false);
            Bitmap fg = adaptive.getForeground() == null ? null
                    : masked(adaptive.getForeground(), -d / 4, d * 3 / 2, true);
            return new Bitmap[] {disc, fg};
        }
        Drawable art = icon != null ? icon : e.banner;
        int color = art == null ? 0xFF3A3A42 : mainColour(art, icon != null);
        Bitmap disc = plainDisc(darkIcons ? 0xFF2A2A2E : color | 0xFF000000);
        if (art == null) return new Bitmap[] {disc, null};
        if (icon != null && (color & 0xFF000000) == 0) {
            // A square icon painted edge to edge: it fills the sphere, cut round, instead of floating as a tile.
            return new Bitmap[] {masked(icon, -d / 20, d * 11 / 10, false), null};
        }
        int w = art.getIntrinsicWidth(), h = art.getIntrinsicHeight();
        Rect at;
        if (icon != null || w <= 0 || h <= 0) {
            int size = Math.round(d * 0.6f);
            at = new Rect((d - size) / 2, (d - size) / 2, (d + size) / 2, (d + size) / 2);
        } else {
            // A banner only: its width at 80% of the sphere, which keeps its corners inside the circle.
            int bw = Math.round(d * 0.8f), bh = Math.min(Math.round(bw * h / (float) w), Math.round(d * 0.45f));
            at = new Rect((d - bw) / 2, (d - bh) / 2, (d + bw) / 2, (d + bh) / 2);
        }
        return new Bitmap[] {disc, centred(art, at)};
    }

    private Drawable appIcon(String pkg) {
        try {
            android.content.pm.ApplicationInfo info = getContext().getPackageManager().getApplicationInfo(pkg, 0);
            return info.icon != 0 ? getContext().getPackageManager().getApplicationIcon(info) : null;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    /**
     * A drawable drawn at offset with size, then cut to the sphere's circle with smooth edges. centre: what it
     * draws is moved to the sphere's middle first, for foregrounds whose art sits off the middle of their layer.
     */
    private Bitmap masked(Drawable layer, int offset, int size, boolean centre) {
        Rect at = new Rect(offset, offset, offset + size, offset + size);
        Bitmap square = centre ? centred(layer, at) : drawn(layer, at);
        Bitmap round = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        new Canvas(round).drawCircle(d / 2f, d / 2f, d / 2f, p);
        square.recycle();
        return round;
    }

    /** The drawable drawn at these bounds on a sphere-sized square; its own bounds are left as they were. */
    private Bitmap drawn(Drawable art, Rect at) {
        Bitmap square = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888);
        Rect keep = new Rect(art.getBounds());
        art.setBounds(at);
        art.draw(new Canvas(square));
        art.setBounds(keep);
        return square;
    }

    /**
     * Drawn at these bounds, then moved so the visible part of the art sits in the middle: many icons (Philips's
     * among them) draw their glyph off the centre of their own canvas, and a sphere shows that at once. Art that
     * fills the square, or sits within a pixel of the middle, stays where it is.
     */
    private Bitmap centred(Drawable art, Rect at) {
        Bitmap square = drawn(art, at);
        int[] px = new int[d * d];
        square.getPixels(px, 0, d, 0, 0, d, d);
        int left = d, top = d, right = -1, bottom = -1;
        for (int y = 0; y < d; y++) {
            for (int x = 0; x < d; x++) {
                if (Color.alpha(px[y * d + x]) < 32) continue;
                if (x < left) left = x;
                if (x > right) right = x;
                if (y < top) top = y;
                if (y > bottom) bottom = y;
            }
        }
        if (right < 0) return square;
        int dx = Math.round((d - 1 - right - left) / 2f), dy = Math.round((d - 1 - bottom - top) / 2f);
        if (Math.abs(dx) <= 1 && Math.abs(dy) <= 1) return square;
        square.recycle();
        Rect moved = new Rect(at);
        moved.offset(dx, dy);
        return drawn(art, moved);
    }

    /** A disc in this colour, a touch lighter at the top. */
    private Bitmap plainDisc(int color) {
        Bitmap disc = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(d / 2f, d * 0.28f, d * 0.75f, lighter(color), color, Shader.TileMode.CLAMP));
        new Canvas(disc).drawCircle(d / 2f, d / 2f, d / 2f, p);
        return disc;
    }

    private static int lighter(int color) {
        int r = Color.red(color), g = Color.green(color), b = Color.blue(color);
        return Color.rgb(r + (255 - r) / 5, g + (255 - g) / 5, b + (255 - b) / 5);
    }


    /**
     * The art's average colour, from an 8 by 8 copy, ignoring transparent pixels. With corners, an icon whose four
     * corners are opaque (a square painted to its edges) comes back with its alpha cleared, to say so.
     */
    private static int mainColour(Drawable art, boolean corners) {
        Bitmap small = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888);
        Rect keep = new Rect(art.getBounds());
        art.setBounds(0, 0, 8, 8);
        art.draw(new Canvas(small));
        art.setBounds(keep);
        long r = 0, g = 0, b = 0, n = 0;
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int c = small.getPixel(x, y);
                if (Color.alpha(c) < 128) continue;
                r += Color.red(c);
                g += Color.green(c);
                b += Color.blue(c);
                n++;
            }
        }
        boolean square = corners && Color.alpha(small.getPixel(0, 0)) > 200 && Color.alpha(small.getPixel(7, 0)) > 200
                && Color.alpha(small.getPixel(0, 7)) > 200 && Color.alpha(small.getPixel(7, 7)) > 200;
        small.recycle();
        int c = n == 0 ? 0xFF3A3A42 : Color.rgb((int) (r / n), (int) (g / n), (int) (b / n));
        return square ? c & 0x00FFFFFF : c;
    }

    // ---- the sidebar ---------------------------------------------------------------------------

    /**
     * Home's apps as spheres, with the sidebar at the left edge: a glass capsule of Apps, Sources and Settings whose
     * names show while it has the focus. Its corners are concentric with the focused item's (item radius plus padding
     * plus edge), so open it is a rounded rectangle, closed a perfect capsule.
     */
    static SphereGrid attach(FrameLayout root, int index, int topDp, String density, boolean light, boolean darkIcons,
                             boolean namesOnFocus, boolean reducedMotion, Listener listener) {
        Context ctx = root.getContext();
        float dp = ctx.getResources().getDisplayMetrics().density;
        FrameLayout home = new FrameLayout(ctx);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        lp.topMargin = Math.round((topDp - HEAD) * dp);
        root.addView(home, index, lp);
        View anchor = new View(ctx);
        home.addView(anchor, new FrameLayout.LayoutParams(Math.round(dp), Math.round(dp)));
        SphereGrid grid = new SphereGrid(ctx, density, light, darkIcons, namesOnFocus, reducedMotion, listener, anchor);
        grid.setId(View.generateViewId());
        home.addView(grid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(6 * dp), edge = Math.max(1, Math.round(dp)), item = Math.round(40 * dp);
        bar.setPadding(pad + edge, pad + edge, pad + edge, pad + edge);
        GradientDrawable glass = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                light ? new int[] {0xD9FFFFFF, 0xB8F4F4F8} : new int[] {0x52FFFFFF, 0x24FFFFFF});
        glass.setCornerRadius(item / 2f + pad + edge);
        glass.setStroke(edge, light ? 0xE6FFFFFF : 0x4DFFFFFF);
        bar.setBackground(glass);
        bar.setElevation(8 * dp);
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START | Gravity.CENTER_VERTICAL);
        barLp.setMarginStart(Math.round(16 * dp));
        // Level with the middle of the spheres, which centre above the page dots.
        barLp.bottomMargin = Math.round(DOTS * dp);
        barLp.topMargin = Math.round(HEAD / 2f * dp);
        home.addView(bar, barLp);

        // Settings has sliders: the gear at the top right is already Android's settings.
        String[] icons = {CcIcon.LAUNCHER, CcIcon.INPUT, CcIcon.SLIDERS};
        int[] names = {R.string.sidebar_apps, R.string.cc_inputs, R.string.sidebar_settings};
        TextView[] items = new TextView[3];
        View.OnFocusChangeListener open = (v, has) -> {
            boolean any = false;
            for (TextView t : items) any |= t.hasFocus();
            for (int i = 0; i < items.length; i++) {
                items[i].setText(any ? ctx.getString(names[i]) : "");
                items[i].setCompoundDrawablePadding(any ? Math.round(10 * dp) : 0);
                items[i].setWidth(any ? Math.round(150 * dp) : item);
            }
        };
        for (int i = 0; i < 3; i++) {
            TextView t = new TextView(ctx);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setPadding(Math.round(9 * dp), 0, Math.round(9 * dp), 0);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            t.setTypeface(UiFont.get(ctx, R.string.font_medium));
            ColorStateList ink = new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}},
                    light ? new int[] {Color.WHITE, 0xC7000000} : new int[] {0xFF111114, 0xD1FFFFFF});
            t.setTextColor(ink);
            Drawable glyph = CcIcon.of(icons[i]);
            glyph.setBounds(0, 0, Math.round(22 * dp), Math.round(22 * dp));
            t.setCompoundDrawablesRelative(glyph, null, null, null);
            t.setCompoundDrawableTintList(ink);
            StateListDrawable bg = new StateListDrawable();
            GradientDrawable on = new GradientDrawable();
            on.setColor(light ? 0xFF1D1D1F : Color.WHITE);
            on.setCornerRadius(item / 2f);
            bg.addState(new int[] {android.R.attr.state_focused}, on);
            if (i == 0) {
                // Apps is the page on screen.
                GradientDrawable here = new GradientDrawable();
                here.setColor(light ? 0x14000000 : 0x2EFFFFFF);
                here.setCornerRadius(item / 2f);
                bg.addState(new int[0], here);
            }
            t.setBackground(bg);
            t.setFocusable(true);
            t.setId(View.generateViewId());
            // The sidebar overlaps the spheres' view, so the way back is named instead of searched for.
            t.setNextFocusRightId(grid.getId());
            t.setContentDescription(ctx.getString(names[i]));
            t.setOnFocusChangeListener(open);
            final int which = i;
            t.setOnClickListener(v -> {
                lastItem = which;
                grid.setNextFocusLeftId(v.getId());
                if (which == 0) grid.requestFocus();
                else listener.onSidebar(which, v);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(item, item);
            if (i > 0) p.topMargin = Math.round(5 * dp);
            p.width = ViewGroup.LayoutParams.WRAP_CONTENT;
            t.setWidth(item);
            bar.addView(t, p);
            items[i] = t;
        }
        grid.bar = items;
        grid.setNextFocusLeftId(items[lastItem].getId());
        return grid;
    }

    /** Back from what a sidebar item opened: the sidebar, open, on that item. */
    void focusBar(int item) {
        bar[item].requestFocus();
    }
}
