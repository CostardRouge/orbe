package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Home settings, after Apple TV's and visionOS's: Home steps back to the left, smaller and still running, as the
 * preview (MainActivity scales it), and this glass sheet comes in from the right. Three tabs, Wallpaper, Spheres and
 * Appearance; every choice of a row is on screen as a pill or a swatch. The focus is the choice: Left and Right apply
 * each one at once, Up and Down change rows, OK only runs an action, Back closes and keeps everything.
 */
final class HomeSheet extends FrameLayout implements View.OnFocusChangeListener {
    /** What Home redraws after a choice (MainActivity.onSheetChanged); NOTHING when it follows the choice itself. */
    static final int NOTHING = -1, BACKDROP = 0, SPHERES = 1, REBUILD = 2;
    static final String[] DENSITIES = {"airy", "standard", "dense"};
    private static final String[] ARROWS = {"↘", "↓", "→", "↗"};
    private static final String[] DIMS = {"0 %", "20 %", "40 %", "60 %"};
    private static final String[] MODES = {Appearance.AUTO, Appearance.LIGHT, Appearance.DARK};
    // A row's kind; INDEX saves the choice's index under the row's key.
    private static final int INDEX = 0, TAB = 1, STYLE = 2, PHOTO = 3, RESET = 4, LAYOUT = 5, DENSITY = 6, ICONS = 7,
            NAMES = 8, MODE = 9;
    // R.array.sheet_words, one array for every label only this sheet uses.
    private static final int W_APPEARANCE = 0, W_LAYOUT = 1, W_SIZE = 2, W_ICONS = 3, W_NAMES = 4, W_RESET = 5,
            W_AIRY = 6, W_ALWAYS = 9;

    /** One row: a title, its choices as pills or swatches, the one in force. */
    private static final class Row {
        int kind;
        String key, title;
        String[] names;
        boolean swatches;
        TextView head;
        Flow options;
        int chosen;
    }

    private final MainActivity host;
    private final boolean light, reducedMotion;
    private final float dp;
    private final SharedPreferences choices;
    private final LinearLayout panel, list;
    private final String[] words;
    private final List<Row> rows = new ArrayList<>();
    private final List<File> images = new ArrayList<>();
    private int tab, at;

    HomeSheet(MainActivity host, boolean light, boolean reducedMotion) {
        super(host);
        this.host = host;
        this.light = light;
        this.reducedMotion = reducedMotion;
        dp = getResources().getDisplayMetrics().density;
        choices = host.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
        words = getResources().getStringArray(R.array.sheet_words);
        panel = new LinearLayout(host);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable glass = new GradientDrawable();
        glass.setColor(light ? 0xF2F7F7FA : 0xEB1C1C22);
        glass.setCornerRadius(px(28));
        glass.setStroke(Math.max(1, px(1)), light ? 0xFFFFFFFF : 0x2EFFFFFF);
        panel.setBackground(glass);
        panel.setElevation(px(16));
        panel.setPadding(px(28), px(26), px(28), 0);
        panel.addView(text(host.getString(R.string.sidebar_settings), 24, light ? Appearance.INK : 0xFFFFFFFF));
        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, px(10), 0, px(28));
        scroll.addView(list);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        // The design's frame: 37 % of the width, at the right edge, 5 % from the top and the bottom.
        int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
        LayoutParams lp = new LayoutParams(Math.round(w * 0.37f), -1, Gravity.END);
        lp.setMargins(0, Math.round(h * 0.05f), Math.round(w * 0.028f), Math.round(h * 0.05f));
        addView(panel, lp);
    }

    private int px(float value) {
        return Math.round(value * dp);
    }

    /** {tab, row}: where the sheet is, to open it there again after Home rebuilds. */
    int[] state() {
        return new int[] {tab, at};
    }

    void open(int tab, int row, boolean animate) {
        this.tab = tab;
        build(row);
        if (!animate) return;
        if (reducedMotion) {
            panel.setAlpha(0f);
            panel.animate().alpha(1f).setDuration(Motion.REDUCED_MS).start();
            return;
        }
        panel.setTranslationX(getResources().getDisplayMetrics().widthPixels * 0.42f);
        panel.animate().translationX(0f).setDuration(450).setInterpolator(new DecelerateInterpolator(2f)).start();
    }

    /** Out to the right (a fade with reduced motion); MainActivity removes the sheet once Home is back. */
    void close() {
        if (reducedMotion) panel.animate().alpha(0f).setDuration(Motion.REDUCED_MS).start();
        else panel.animate().translationX(getResources().getDisplayMetrics().widthPixels * 0.42f).setDuration(350)
                .setInterpolator(new DecelerateInterpolator(1.5f)).start();
    }

    // ---- rows ----------------------------------------------------------------------------------

    private String s(int id) {
        return getContext().getString(id);
    }

    private String style() {
        String s = choices.getString(Config.BG_STYLE_KEY, Backdrop.STYLES[0]);
        return Arrays.asList(Backdrop.STYLES).contains(s) ? s : Backdrop.STYLES[0];
    }

    private void build(int focusRow) {
        rows.clear();
        list.removeAllViews();
        Config config = Config.load(getContext());
        Resources res = getResources();
        row(TAB, null, null, new String[] {s(R.string.wallpaper_label), s(R.string.home_layout_spheres),
                words[W_APPEARANCE]}, null, tab);
        if (tab == 0) {
            String style = style();
            String[] styles = res.getStringArray(R.array.wp_styles);
            row(STYLE, null, s(R.string.wp_style), styles, null, Arrays.asList(Backdrop.STYLES).indexOf(style));
            int[][] palettes = light ? Backdrop.LIGHT_PALETTES : Backdrop.PALETTES;
            switch (style) {
                case "photo":
                    photos(styles[0]);
                    break;
                case "color": {
                    int[] colours = light ? Backdrop.LIGHT_COLOURS : Backdrop.COLOURS;
                    int[][] swatches = new int[colours.length][];
                    for (int k = 0; k < colours.length; k++) swatches[k] = new int[] {colours[k]};
                    index("bg_colour", styles[1], res.getStringArray(R.array.wp_colours), swatches, 0);
                    break;
                }
                case "gradient":
                    index("bg_palette", s(R.string.wp_palette), res.getStringArray(R.array.wp_palettes), palettes, 0);
                    index("bg_shape", s(R.string.wp_shape), res.getStringArray(R.array.wp_shapes), null, 0);
                    index("bg_angle", s(R.string.wp_direction), ARROWS, null, 0);
                    break;
                default:
                    index("bg_animation", s(R.string.wp_animation), res.getStringArray(R.array.wp_animations), null, 0);
                    index("bg_palette", s(R.string.wp_palette), res.getStringArray(R.array.wp_palettes), palettes, 0);
                    index("bg_speed", s(R.string.wp_speed), res.getStringArray(R.array.wp_speeds), null, 1);
            }
            index("bg_dim", s(R.string.wp_dim), DIMS, null, 0);
            row(RESET, null, null, new String[] {words[W_RESET]}, null, 0);
        } else if (tab == 1) {
            boolean spheres = "spheres".equals(config.homeLayout);
            row(LAYOUT, null, words[W_LAYOUT], new String[] {s(R.string.home_layout_grid), s(R.string.home_layout_spheres)},
                    null, spheres ? 1 : 0);
            if (spheres) {
                String[] sizes = new String[3];
                for (int k = 0; k < 3; k++) {
                    StringBuilder b = new StringBuilder(words[W_AIRY + k]).append(' ');
                    for (int n : SphereGrid.ROWS[k]) b.append(b.charAt(b.length() - 1) == ' ' ? " " : "·").append(n);
                    sizes[k] = b.toString();
                }
                row(DENSITY, null, words[W_SIZE], sizes, null, Arrays.asList(DENSITIES).indexOf(config.sphereDensity));
                // Dark discs only exist in the dark appearance.
                if (!light) row(ICONS, null, words[W_ICONS], new String[] {res.getStringArray(R.array.wp_styles)[1],
                        s(R.string.appearance_dark)}, null, config.darkIcons ? 1 : 0);
                row(NAMES, null, words[W_NAMES], Arrays.copyOfRange(words, W_ALWAYS, W_ALWAYS + 2), null,
                        config.sphereNamesOnFocus ? 1 : 0);
            }
        } else {
            row(MODE, null, words[W_APPEARANCE], new String[] {s(R.string.appearance_auto_label), s(R.string.appearance_light),
                    s(R.string.appearance_dark)}, null, Arrays.asList(MODES).indexOf(Appearance.chosenMode(getContext(),
                    config.appearanceMode)));
        }
        focus(Math.max(0, Math.min(focusRow, rows.size() - 1)));
    }

    private void index(String key, String title, String[] names, int[][] swatches, int fallback) {
        row(INDEX, key, title, names, swatches, Backdrop.Spec.pick(choices, key, names.length, fallback));
    }

    /** The theme's own choice, each of its pictures, then none. */
    private void photos(String title) {
        File dir = Config.dir(getContext());
        images.clear();
        images.addAll(WallpaperRotation.images(dir == null ? null : new File(dir, "wallpapers")));
        File single = dir == null ? null : new File(dir, Config.WALLPAPER_NAME);
        if (single != null && single.isFile()) images.add(0, single);
        String[] names = new String[images.size() + 2];
        names[0] = s(R.string.wallpaper_theme_default);
        names[names.length - 1] = s(R.string.wallpaper_none);
        String chosen = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        int c = "none".equals(chosen) ? names.length - 1 : 0;
        for (int k = 0; k < images.size(); k++) {
            String name = images.get(k).getName();
            names[k + 1] = name.replaceFirst("\\.[^.]+$", "");
            if (name.equals(chosen)) c = k + 1;
        }
        row(PHOTO, null, title, names, null, c);
    }

    /**
     * Saves the choice, moves Launcher settings' change count (MainActivity follows it) and has Home redraw. Choosing
     * anything on the Wallpaper tab makes the page's style the one in force.
     */
    private void apply(Row r, int i) {
        SharedPreferences.Editor e = choices.edit();
        int what = BACKDROP;
        switch (r.kind) {
            case TAB:
                tab = i;
                build(0);
                return;
            case STYLE:
                e.putString(Config.BG_STYLE_KEY, Backdrop.STYLES[i]);
                break;
            case PHOTO:
                e.putString(Config.BG_STYLE_KEY, "photo");
                if (i == 0) e.remove(Config.WALLPAPER_CHOICE_KEY);
                else e.putString(Config.WALLPAPER_CHOICE_KEY, i > images.size() ? "none" : images.get(i - 1).getName());
                break;
            case RESET:
                for (String k : new String[] {Config.BG_STYLE_KEY, Config.WALLPAPER_CHOICE_KEY, "bg_colour", "bg_palette",
                        "bg_shape", "bg_angle", "bg_animation", "bg_speed", "bg_dim", "bg_grain"}) e.remove(k);
                break;
            case LAYOUT:
                e.putString(Config.HOME_LAYOUT_KEY, i == 1 ? "spheres" : "grid");
                what = REBUILD;
                break;
            case DENSITY:
                e.putString(Config.SPHERE_DENSITY_KEY, DENSITIES[i]);
                what = SPHERES;
                break;
            case ICONS:
            case NAMES:
                e.putBoolean(r.kind == ICONS ? Config.DARK_ICONS_KEY : Config.SPHERE_NAMES_KEY, i == 1);
                what = SPHERES;
                break;
            case MODE:
                // Home follows Appearance.KEY by itself (MainActivity's appearanceWatch), rebuilding when light flips.
                e.putString(Appearance.KEY, MODES[i]);
                what = NOTHING;
                break;
            default:
                e.putString(Config.BG_STYLE_KEY, style()).putInt(r.key, i);
        }
        e.putLong(Config.SETTINGS_REVISION_KEY, choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
        host.onSheetChanged(what);
        if (r.kind == STYLE || r.kind == RESET) build(at);
    }

    private void row(int kind, String key, String title, String[] names, int[][] swatches, int chosen) {
        Context ctx = getContext();
        Row r = new Row();
        r.kind = kind;
        r.key = key;
        r.title = title;
        r.names = names;
        r.swatches = swatches != null;
        r.chosen = Math.max(0, Math.min(chosen, names.length - 1));
        if (title != null) {
            r.head = text(title, 13, light ? 0x8C000000 : 0x8CFFFFFF);
            r.head.setAllCaps(true);
            r.head.setLetterSpacing(0.06f);
            r.head.setPadding(px(4), px(16), 0, 0);
            list.addView(r.head);
        }
        r.options = new Flow(ctx, px(r.swatches ? 12 : 8), px(10));
        r.options.setPadding(px(5), px(8), px(5), px(8));
        for (int k = 0; k < names.length; k++) {
            View v;
            ViewGroup.LayoutParams lp;
            if (r.swatches) {
                v = new View(ctx);
                v.setBackground(swatch(swatches[k]));
                v.setContentDescription(names[k]);
                lp = new ViewGroup.LayoutParams(px(34), px(34));
            } else {
                TextView t = text(names[k], 15, 0);
                t.setTextColor(new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}}, light
                        ? new int[] {0xFFFFFFFF, Appearance.INK} : new int[] {0xFF111114, 0xE6FFFFFF}));
                t.setGravity(Gravity.CENTER);
                t.setPadding(px(16), 0, px(16), 0);
                t.setMaxWidth(px(210));
                t.setEllipsize(TextUtils.TruncateAt.END);
                t.setBackground(pill());
                v = t;
                lp = new ViewGroup.LayoutParams(-2, px(38));
            }
            v.setFocusable(true);
            v.setOnFocusChangeListener(this);
            r.options.addView(v, lp);
        }
        list.addView(r.options);
        rows.add(r);
        mark(r);
    }

    private void mark(Row r) {
        for (int k = 0; k < r.options.getChildCount(); k++) r.options.getChildAt(k).setSelected(r.kind != RESET && k == r.chosen);
        // A swatch has no word on it: its name follows the row's title.
        if (r.head != null) r.head.setText(r.swatches ? r.title + "  ·  " + r.names[r.chosen] : r.title);
    }

    private void focus(int row) {
        at = row;
        Row r = rows.get(row);
        r.options.getChildAt(r.chosen).requestFocus();
    }

    // ---- keys ----------------------------------------------------------------------------------

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
            if (!down && !event.isCanceled()) host.closeSheet(true);
            return true;
        }
        if (at >= rows.size()) return super.dispatchKeyEvent(event);
        Row r = rows.get(at);
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT: {
                int to = r.chosen + (code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                if (down && r.kind != RESET && to >= 0 && to < r.names.length) {
                    r.chosen = to;
                    mark(r);
                    r.options.getChildAt(to).requestFocus();
                    apply(r, to);
                }
                return true;
            }
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN: {
                int to = at + (code == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1);
                if (down && to >= 0 && to < rows.size()) focus(to);
                return true;
            }
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (!down && r.kind == RESET) apply(r, 0);
                return true;
            default:
                return super.dispatchKeyEvent(event);
        }
    }

    // ---- drawing -------------------------------------------------------------------------------

    private TextView text(CharSequence s, float sp, int color) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(UiFont.get(getContext(), R.string.font_medium));
        t.setSingleLine(true);
        return t;
    }

    /** The focused choice grows a little, as tvOS lifts it. */
    @Override
    public void onFocusChange(View v, boolean has) {
        float s = has ? (v instanceof TextView ? 1.06f : 1.22f) : 1f;
        if (reducedMotion) {
            v.setScaleX(s);
            v.setScaleY(s);
        } else {
            v.animate().scaleX(s).scaleY(s).setDuration(160).start();
        }
    }

    /** Focused white (dark in the light appearance), chosen half-lit, the others a faint glass. */
    private StateListDrawable pill() {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[] {android.R.attr.state_focused}, shape(light ? 0xFF1D1D1F : 0xFFFFFFFF, null, 0, 0));
        d.addState(new int[] {android.R.attr.state_selected}, shape(light ? 0x29000000 : 0x47FFFFFF, null, 0, 0));
        d.addState(new int[0], shape(light ? 0x0F000000 : 0x17FFFFFF, null, 0, 0));
        return d;
    }

    /** A disc of the colour or the palette, ringed when chosen and more when focused. */
    private StateListDrawable swatch(int[] colours) {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[] {android.R.attr.state_focused}, shape(0, colours, px(3), light ? Appearance.INK : 0xFFFFFFFF));
        d.addState(new int[] {android.R.attr.state_selected}, shape(0, colours, px(2), light ? 0x8C000000 : 0xB3FFFFFF));
        d.addState(new int[0], shape(0, colours, Math.max(1, px(1)), light ? 0x1F000000 : 0x33FFFFFF));
        return d;
    }

    private GradientDrawable shape(int fill, int[] colours, int stroke, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        if (colours == null) {
            g.setColor(fill);
            g.setCornerRadius(px(19));
            return g;
        }
        g.setShape(GradientDrawable.OVAL);
        if (colours.length == 1) g.setColor(colours[0]);
        else {
            g.setOrientation(GradientDrawable.Orientation.TL_BR);
            g.setColors(colours);
        }
        g.setStroke(stroke, strokeColor);
        return g;
    }

    /** Choices in lines that wrap at the panel's edge, so that every one stays in view. */
    private static final class Flow extends ViewGroup {
        private final int gap, lineGap;

        Flow(Context ctx, int gap, int lineGap) {
            super(ctx);
            this.gap = gap;
            this.lineGap = lineGap;
            setClipChildren(false);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec), max = width - getPaddingLeft() - getPaddingRight();
            int x = 0, y = 0, line = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                LayoutParams lp = c.getLayoutParams();
                c.measure(lp.width >= 0 ? MeasureSpec.makeMeasureSpec(lp.width, MeasureSpec.EXACTLY)
                        : MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(lp.height, MeasureSpec.EXACTLY));
                if (x > 0 && x + c.getMeasuredWidth() > max) {
                    x = 0;
                    y += line + lineGap;
                    line = 0;
                }
                x += c.getMeasuredWidth() + gap;
                line = Math.max(line, c.getMeasuredHeight());
            }
            setMeasuredDimension(width, y + line + getPaddingTop() + getPaddingBottom());
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int width = r - l, max = width - getPaddingLeft() - getPaddingRight();
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            int x = 0, y = getPaddingTop(), line = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                int w = c.getMeasuredWidth(), h = c.getMeasuredHeight();
                if (x > 0 && x + w > max) {
                    x = 0;
                    y += line + lineGap;
                    line = 0;
                }
                int left = rtl ? width - getPaddingRight() - x - w : getPaddingLeft() + x;
                c.layout(left, y, left + w, y + h);
                x += w + gap;
                line = Math.max(line, h);
            }
        }
    }
}
