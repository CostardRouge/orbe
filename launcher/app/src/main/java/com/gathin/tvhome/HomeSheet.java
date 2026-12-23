package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Home settings, after Apple TV's and visionOS's (the design's variant B): Home steps back to the left, smaller and
 * still running, as the preview (MainActivity scales it), over the same wallpaper blurred and veiled, and this glass
 * sheet comes in from the right. A title, three tabs (Wallpaper, Spheres, Appearance), then rows that show every
 * choice: cards with a picture, swatches, segments, chips, a button. The focus is the choice: Left and Right apply
 * each one at once, Up and Down change rows (the tabs are the first), OK only runs an action (a button, a hidden app
 * to bring back), Back closes and keeps everything. Sizes are the design's, in 1280-wide units, so the sheet looks the same on every screen.
 */
final class HomeSheet extends FrameLayout implements View.OnFocusChangeListener {
    /** What Home redraws after a choice (MainActivity.onSheetChanged); NOTHING when it follows the choice itself. */
    static final int NOTHING = -1, BACKDROP = 0, SPHERES = 1, REBUILD = 2, TILES = 3;
    static final String[] DENSITIES = {"airy", "standard", "dense"};
    /** Home's place while the sheet is open, in the design's 1280 × 720 units: scaled, moved, its corners. */
    static final float HOME_SCALE = 0.5375f, HOME_X = 36, HOME_Y = 168, HOME_RADIUS = 64;
    private static final String[] ARROWS = {"↘", "↓", "→", "↗"};
    private static final String[] DIMS = {"0 %", "20 %", "40 %", "60 %"};
    private static final String[] MODES = {Appearance.AUTO, Appearance.LIGHT, Appearance.DARK};
    private static final String[] SWITCHES = {"sun", Appearance.SCHEDULE};
    // What a row sets; INDEX saves the choice's index under the row's key.
    private static final int INDEX = 0, TAB = 1, STYLE = 2, PHOTO = 3, RESET = 4, LAYOUT = 5, DENSITY = 6, ICONS = 7,
            NAMES = 8, MODE = 9, SWITCH = 10, HIDDEN = 11;
    // How a row shows its choices.
    private static final int TABS = 0, CARDS = 1, SWATCHES = 2, SEGMENTS = 3, CHIPS = 4, BUTTON = 5;
    // R.array.sheet_words, one array for every label only this sheet uses.
    private static final int W_APPEARANCE = 0, W_LAYOUT = 1, W_SIZE = 2, W_ICONS = 3, W_NAMES = 4, W_RESET = 5,
            W_AIRY = 6, W_ALWAYS = 9, W_TITLE = 11, W_KEEPS = 12, W_DARK_ONLY = 13, W_PER_PAGE = 14, W_SWITCH = 15,
            W_SUN = 16, W_LIGHT_FROM = 18;
    /** The tabs' icons: a picture, five spheres, half a disc. */
    private static final String[] TAB_ICONS = {"M4,6h16v12H4zM4,15l4,-4l4,4l3,-3l5,5M15.5,9.5h0.01",
            "M7,9.5a2.5,2.5 0,1 0,0.01,0zM17,9.5a2.5,2.5 0,1 0,0.01,0zM12,14.5a2.5,2.5 0,1 0,0.01,0z"
                    + "M7,4a2,2 0,1 0,0.01,0zM17,4a2,2 0,1 0,0.01,0z", CcIcon.CONTRAST};
    private static final int ACCENT = 0xFF0A84FF;

    /** One row: a title, every choice, the one in force. */
    private static final class Row {
        final int kind, look;
        final String key, title;
        final String[] names;
        int chosen;
        Drawable[] pictures;
        String[] marks;
        boolean[] off;
        String note;
        LinearLayout box;
        TextView head, value;
        View[] items;
        TextView[] labels;
        View[] checks;

        Row(int kind, int look, String key, String title, String[] names, int chosen) {
            this.kind = kind;
            this.look = look;
            this.key = key;
            this.title = title;
            this.names = names;
            this.chosen = Math.max(0, Math.min(chosen, names.length - 1));
        }

        boolean off(int i) {
            return off != null && off[i];
        }
    }

    /** What grows when a choice takes the focus, and by how much. */
    private static final class Lift {
        final View target;
        final float scale;

        Lift(View target, float scale) {
            this.target = target;
            this.scale = scale;
        }
    }

    private final MainActivity host;
    private final boolean light, reducedMotion;
    private final float unit;
    private final int tx, tx2, chip, on, fbg, ftx, line;
    private final Typeface regular, medium, semibold, bold;
    private final SharedPreferences choices;
    private final LinearLayout panel, tabBar, list;
    private final ScrollView scroll;
    private final String[] words;
    private final List<Row> rows = new ArrayList<>();
    private final List<File> images = new ArrayList<>();
    private final Map<File, Bitmap> thumbs = new HashMap<>();
    /** The hidden apps' packages, as their row lists them. */
    private String[] hidden;
    private int tab, at;

    HomeSheet(MainActivity host, boolean light, boolean reducedMotion) {
        super(host);
        this.host = host;
        this.light = light;
        this.reducedMotion = reducedMotion;
        unit = getResources().getDisplayMetrics().widthPixels / 1280f;
        tx = light ? 0xFF111114 : 0xFFF5F5F7;
        tx2 = light ? 0x85000000 : 0x8FFFFFFF;
        chip = light ? 0x0E000000 : 0x14FFFFFF;
        on = light ? 0xFFFFFFFF : 0x33FFFFFF;
        fbg = light ? 0xFF1D1D1F : 0xFFFFFFFF;
        ftx = light ? 0xFFFFFFFF : 0xFF111114;
        line = light ? 0x1A000000 : 0x29FFFFFF;
        regular = UiFont.get(host, R.string.font_regular);
        medium = UiFont.get(host, R.string.font_medium);
        semibold = UiFont.get(host, R.string.font_semibold);
        bold = UiFont.get(host, R.string.font_bold);
        choices = host.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
        words = getResources().getStringArray(R.array.sheet_words);

        panel = new LinearLayout(host);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable glass = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                light ? new int[] {0xCCFFFFFF, 0xB8F6F6FA} : new int[] {0xA82C2C34, 0x941E1E24});
        glass.setCornerRadius(u(40));
        glass.setStroke(Math.max(1, u(1)), line);
        panel.setBackground(glass);
        panel.setElevation(u(30));
        panel.setPadding(u(22), u(26), u(22), 0);

        LinearLayout header = new LinearLayout(host);
        header.setGravity(Gravity.BOTTOM);
        header.setPadding(u(6), 0, u(6), 0);
        header.addView(text(words[W_TITLE], 24, tx, bold), new LinearLayout.LayoutParams(0, -2, 1f));
        header.addView(text(words[W_KEEPS], 14, tx2, regular));
        panel.addView(header);

        tabBar = new LinearLayout(host);
        tabBar.setPadding(u(4), u(4), u(4), u(4));
        tabBar.setBackground(round(chip, 16));
        LinearLayout.LayoutParams tabs = new LinearLayout.LayoutParams(-1, -2);
        tabs.topMargin = u(14);
        panel.addView(tabBar, tabs);

        scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, u(14), 0, u(26));
        list.setClipChildren(false);
        scroll.addView(list);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        LayoutParams lp = new LayoutParams(u(476), u(648), Gravity.TOP | Gravity.END);
        lp.setMargins(0, u(36), u(36), 0);
        lp.setMarginEnd(u(36));
        addView(panel, lp);
    }

    /** A length in the design's 1280-wide units, in pixels. */
    private int u(float value) {
        return Math.round(value * unit);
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
        panel.setTranslationX(u(540));
        panel.setAlpha(0f);
        panel.animate().translationX(0f).alpha(1f).setDuration(620).setInterpolator(new DecelerateInterpolator(2.2f)).start();
    }

    /** Out to the right (a fade with reduced motion); MainActivity removes the sheet once Home is back. */
    void close() {
        if (reducedMotion) panel.animate().alpha(0f).setDuration(Motion.REDUCED_MS).start();
        else panel.animate().translationX(u(540)).alpha(0f).setDuration(420)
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

    private int pick(String key, int count, int fallback) {
        return Backdrop.Spec.pick(choices, key, count, fallback);
    }

    private void build(int focusRow) {
        rows.clear();
        list.removeAllViews();
        tabBar.removeAllViews();
        Config config = Config.load(getContext());
        Resources res = getResources();
        add(new Row(TAB, TABS, null, null, new String[] {s(R.string.wallpaper_label), s(R.string.home_layout_spheres),
                words[W_APPEARANCE]}, tab));
        if (tab == 0) {
            String style = style();
            String[] styles = res.getStringArray(R.array.wp_styles);
            int[][] palettes = light ? Backdrop.LIGHT_PALETTES : Backdrop.PALETTES;
            int[] colours = light ? Backdrop.LIGHT_COLOURS : Backdrop.COLOURS;
            int palette = pick("bg_palette", palettes.length, 0);
            String[] animations = res.getStringArray(R.array.wp_animations);
            int animation = pick("bg_animation", animations.length, 0);
            photoFiles();
            Row r = new Row(STYLE, CARDS, null, s(R.string.wp_style), styles, Arrays.asList(Backdrop.STYLES).indexOf(style));
            float w = cardWidth(4);
            r.pictures = new Drawable[] {photo(images.isEmpty() ? null : images.get(0)),
                    flat(colours[pick("bg_colour", colours.length, 0)]),
                    gradient(palettes[palette], pick("bg_shape", 3, 0), pick("bg_angle", 4, 0), w),
                    animation(animation, palettes[palette], w)};
            add(r);
            switch (style) {
                case "photo":
                    photos(styles[0]);
                    break;
                case "color": {
                    Row c = new Row(INDEX, SWATCHES, "bg_colour", styles[1], res.getStringArray(R.array.wp_colours), 0);
                    c.chosen = pick(c.key, c.names.length, 0);
                    c.pictures = new Drawable[colours.length];
                    for (int k = 0; k < colours.length; k++) c.pictures[k] = flat(colours[k]);
                    add(c);
                    break;
                }
                case "gradient":
                    add(palettes(palettes));
                    index("bg_shape", s(R.string.wp_shape), res.getStringArray(R.array.wp_shapes), 0);
                    index("bg_angle", s(R.string.wp_direction), ARROWS, 0);
                    break;
                default: {
                    Row a = new Row(INDEX, CHIPS, "bg_animation", s(R.string.wp_animation), animations, animation);
                    a.pictures = new Drawable[animations.length];
                    for (int k = 0; k < animations.length; k++) a.pictures[k] = animation(k, palettes[palette], u(20));
                    add(a);
                    add(palettes(palettes));
                    index("bg_speed", s(R.string.wp_speed), res.getStringArray(R.array.wp_speeds), 1);
                }
            }
            index("bg_dim", s(R.string.wp_dim), DIMS, 0);
            add(new Row(RESET, BUTTON, null, words[W_RESET], new String[] {words[W_RESET]}, 0));
        } else if (tab == 1) {
            boolean spheres = "spheres".equals(config.homeLayout);
            Row r = new Row(LAYOUT, CARDS, null, words[W_LAYOUT],
                    new String[] {s(R.string.home_layout_grid), s(R.string.home_layout_spheres)}, spheres ? 1 : 0);
            r.pictures = new Drawable[] {new Thumb(Thumb.GRID, null, 0xA0FFFFFF), new Thumb(Thumb.DOTS, SphereGrid.ROWS[0], 0xB8FFFFFF)};
            add(r);
            if (spheres) {
                int density = Math.max(0, Arrays.asList(DENSITIES).indexOf(config.sphereDensity));
                Row d = new Row(DENSITY, CARDS, null, words[W_SIZE], Arrays.copyOfRange(words, W_AIRY, W_AIRY + 3), density);
                d.pictures = new Drawable[3];
                d.marks = new String[3];
                for (int k = 0; k < 3; k++) {
                    d.pictures[k] = new Thumb(Thumb.DOTS, SphereGrid.ROWS[k], 0x8CFFFFFF);
                    StringBuilder b = new StringBuilder();
                    for (int n : SphereGrid.ROWS[k]) b.append(b.length() == 0 ? "" : "·").append(n);
                    d.marks[k] = b.toString();
                }
                int count = 0;
                for (int n : SphereGrid.ROWS[d.chosen]) count += n;
                d.note = String.format(Locale.getDefault(), words[W_PER_PAGE], count);
                add(d);
                // Dark discs only exist in the dark appearance: in the light one, the choice is there but off.
                Row i = new Row(ICONS, SEGMENTS, null, words[W_ICONS], new String[] {res.getStringArray(R.array.wp_styles)[1],
                        s(R.string.appearance_dark)}, !light && config.darkIcons ? 1 : 0);
                if (light) {
                    i.off = new boolean[] {false, true};
                    i.note = words[W_DARK_ONLY];
                }
                add(i);
                add(new Row(NAMES, SEGMENTS, null, words[W_NAMES], Arrays.copyOfRange(words, W_ALWAYS, W_ALWAYS + 2),
                        config.sphereNamesOnFocus ? 1 : 0));
            }
            hiddenApps(config);
        } else {
            String mode = Appearance.chosenMode(getContext(), config.appearanceMode);
            Row r = new Row(MODE, CARDS, null, words[W_APPEARANCE], new String[] {s(R.string.appearance_auto_label),
                    s(R.string.appearance_light), s(R.string.appearance_dark)}, Arrays.asList(MODES).indexOf(mode));
            r.pictures = new Drawable[] {new Thumb(Thumb.SPLIT, null, 0),
                    new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {0xFFFFFFFF, 0xFFE9E9EF}),
                    new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {0xFF2C2C30, 0xFF0E0E10})};
            add(r);
            if (Appearance.AUTO.equals(mode)) {
                String auto = Appearance.SCHEDULE.equals(config.appearanceAuto) ? Appearance.SCHEDULE : "sun";
                Row w = new Row(SWITCH, SEGMENTS, null, words[W_SWITCH], Arrays.copyOfRange(words, W_SUN, W_SUN + 2),
                        Arrays.asList(SWITCHES).indexOf(auto));
                int[] window = Appearance.window(getContext(), auto, config.appearanceLightAt, config.appearanceDarkAt);
                if (window != null) w.note = String.format(Locale.getDefault(), words[W_LIGHT_FROM], hhmm(window[0]), hhmm(window[1]));
                add(w);
            }
        }
        focus(Math.max(0, Math.min(focusRow, rows.size() - 1)));
    }

    /** The apps the owner hid from Home that are still installed, by name; no row when there are none. */
    private void hiddenApps(Config config) {
        PackageManager pm = getContext().getPackageManager();
        Map<String, String> found = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String pkg : LibraryApps.loadRemoved(getContext())) {
            try {
                String own = config.appLabels.get(pkg);
                String label = Cards.cleanLabel(own != null ? own
                        : String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0))), pkg);
                // Two apps of one name: the second also carries its package, so neither is lost.
                found.put(found.containsKey(label) ? label + " · " + pkg : label, pkg);
            } catch (PackageManager.NameNotFoundException e) {
                // Uninstalled since: nothing to bring back.
            }
        }
        if (found.isEmpty()) return;
        hidden = found.values().toArray(new String[0]);
        Row r = new Row(HIDDEN, CHIPS, null, s(R.string.sheet_hidden), found.keySet().toArray(new String[0]), 0);
        r.pictures = new Drawable[hidden.length];
        for (int k = 0; k < hidden.length; k++) {
            try {
                r.pictures[k] = pm.getApplicationIcon(hidden[k]).mutate();
            } catch (PackageManager.NameNotFoundException e) {
                r.pictures[k] = flat(line);
            }
        }
        r.note = s(R.string.sheet_hidden_note);
        add(r);
    }

    private static String hhmm(int minutes) {
        return String.format(Locale.ROOT, "%d:%02d", minutes / 60, minutes % 60);
    }

    private void index(String key, String title, String[] names, int fallback) {
        add(new Row(INDEX, SEGMENTS, key, title, names, pick(key, names.length, fallback)));
    }

    private Row palettes(int[][] palettes) {
        String[] names = getResources().getStringArray(R.array.wp_palettes);
        Row r = new Row(INDEX, SWATCHES, "bg_palette", s(R.string.wp_palette), names, pick("bg_palette", names.length, 0));
        r.pictures = new Drawable[palettes.length];
        for (int k = 0; k < palettes.length; k++) {
            r.pictures[k] = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {palettes[k][1], palettes[k][2]});
        }
        return r;
    }

    /** The theme's pictures: its single wallpaper first, then its rotation. */
    private void photoFiles() {
        File dir = Config.dir(getContext());
        images.clear();
        images.addAll(WallpaperRotation.images(dir == null ? null : new File(dir, "wallpapers")));
        File single = dir == null ? null : new File(dir, Config.WALLPAPER_NAME);
        if (single != null && single.isFile()) images.add(0, single);
    }

    /** The theme's own choice, each of its pictures, then none. */
    private void photos(String title) {
        String[] names = new String[images.size() + 2];
        Drawable[] pictures = new Drawable[names.length];
        names[0] = s(R.string.wallpaper_theme_default);
        pictures[0] = photo(images.isEmpty() ? null : images.get(0));
        names[names.length - 1] = s(R.string.wallpaper_none);
        pictures[names.length - 1] = flat(light ? 0xFFE9EBF0 : 0xFF000000);
        String chosen = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        int c = "none".equals(chosen) ? names.length - 1 : 0;
        for (int k = 0; k < images.size(); k++) {
            String name = images.get(k).getName();
            names[k + 1] = name.replaceFirst("\\.[^.]+$", "");
            pictures[k + 1] = photo(images.get(k));
            if (name.equals(chosen)) c = k + 1;
        }
        Row r = new Row(PHOTO, CARDS, null, title, names, c);
        r.pictures = pictures;
        if (images.size() > 1) {
            r.marks = new String[names.length];
            r.marks[0] = "⟳";
        }
        add(r);
    }

    /**
     * Saves the choice, moves Launcher settings' change count (MainActivity follows it) and has Home redraw. Choosing
     * anything on the Wallpaper tab makes the page's style the one in force.
     */
    private void apply(Row r, int i) {
        SharedPreferences.Editor e = choices.edit();
        int what = BACKDROP;
        boolean again = false;
        switch (r.kind) {
            case TAB:
                tab = i;
                build(0);
                return;
            case STYLE:
                e.putString(Config.BG_STYLE_KEY, Backdrop.STYLES[i]);
                again = true;
                break;
            case PHOTO:
                e.putString(Config.BG_STYLE_KEY, "photo");
                if (i == 0) e.remove(Config.WALLPAPER_CHOICE_KEY);
                else e.putString(Config.WALLPAPER_CHOICE_KEY, i > images.size() ? "none" : images.get(i - 1).getName());
                break;
            case RESET:
                for (String k : new String[] {Config.BG_STYLE_KEY, Config.WALLPAPER_CHOICE_KEY, "bg_colour", "bg_palette",
                        "bg_shape", "bg_angle", "bg_animation", "bg_speed", "bg_dim", "bg_grain"}) e.remove(k);
                again = true;
                break;
            case LAYOUT:
                e.putString(Config.HOME_LAYOUT_KEY, i == 1 ? "spheres" : "grid");
                what = REBUILD;
                break;
            case DENSITY:
                e.putString(Config.SPHERE_DENSITY_KEY, DENSITIES[i]);
                what = SPHERES;
                again = true;
                break;
            case ICONS:
            case NAMES:
                e.putBoolean(r.kind == ICONS ? Config.DARK_ICONS_KEY : Config.SPHERE_NAMES_KEY, i == 1);
                what = SPHERES;
                break;
            case HIDDEN:
                if (!LibraryApps.save(getContext(), hidden[i], true)) {
                    Toast.makeText(getContext(), R.string.library_save_failed, Toast.LENGTH_LONG).show();
                    return;
                }
                what = TILES;
                again = true;
                break;
            case MODE:
                // Home follows Appearance.KEY by itself (MainActivity's appearanceWatch), rebuilding when light flips.
                e.putString(Appearance.KEY, MODES[i]);
                what = NOTHING;
                again = true;
                break;
            case SWITCH:
                e.putString(Appearance.AUTO_KEY, SWITCHES[i]);
                what = NOTHING;
                again = true;
                break;
            default:
                e.putString(Config.BG_STYLE_KEY, style()).putInt(r.key, i);
                // The style cards show the palette and the animation in force.
                again = "bg_palette".equals(r.key) || "bg_animation".equals(r.key) || "bg_colour".equals(r.key)
                        || "bg_shape".equals(r.key) || "bg_angle".equals(r.key);
        }
        e.putLong(Config.SETTINGS_REVISION_KEY, choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
        host.onSheetChanged(what);
        if (again && !host.isFinishing()) build(at);
    }

    private float cardWidth(int count) {
        int n = Math.min(count, 4);
        return (u(408) - (n - 1) * u(8)) / (float) n;
    }

    private void add(Row r) {
        Context ctx = getContext();
        int n = r.names.length;
        r.items = new View[n];
        r.labels = new TextView[n];
        ViewGroup options;
        switch (r.look) {
            case TABS: {
                options = tabBar;
                for (int k = 0; k < n; k++) {
                    LinearLayout t = new LinearLayout(ctx);
                    t.setGravity(Gravity.CENTER);
                    t.setBackground(states(fbg, on, 0, 12));
                    ImageView icon = new ImageView(ctx);
                    CcIcon d = CcIcon.of(TAB_ICONS[k]);
                    d.setTintList(colours(ftx, tx, tx2));
                    icon.setImageDrawable(d);
                    icon.setDuplicateParentStateEnabled(true);
                    t.addView(icon, new LinearLayout.LayoutParams(u(20), u(20)));
                    TextView l = text(r.names[k], 15, 0, medium);
                    l.setTextColor(colours(ftx, tx, tx2));
                    l.setDuplicateParentStateEnabled(true);
                    LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-2, -2);
                    llp.setMarginStart(u(8));
                    t.addView(l, llp);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, u(42), 1f);
                    lp.setMargins(u(2), 0, u(2), 0);
                    tabBar.addView(t, lp);
                    r.items[k] = t;
                    r.labels[k] = l;
                    t.setTag(new Lift(t, 1.04f));
                }
                break;
            }
            case CARDS: {
                Flow flow = new Flow(ctx, u(8), u(10));
                int w = Math.round(cardWidth(n)), h = Math.round(w * 9f / 16f);
                r.checks = new View[n];
                for (int k = 0; k < n; k++) {
                    LinearLayout card = new LinearLayout(ctx);
                    card.setOrientation(LinearLayout.VERTICAL);
                    card.setGravity(Gravity.CENTER_HORIZONTAL);
                    FrameLayout pic = new FrameLayout(ctx);
                    pic.setBackground(r.pictures[k]);
                    pic.setForeground(ring());
                    pic.setDuplicateParentStateEnabled(true);
                    pic.setOutlineProvider(new ViewOutlineProvider() {
                        @Override
                        public void getOutline(View v, Outline outline) {
                            outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), u(10));
                        }
                    });
                    pic.setClipToOutline(true);
                    if (r.marks != null && r.marks[k] != null) {
                        TextView m = text(r.marks[k], 13, 0xEBFFFFFF, bold);
                        m.setShadowLayer(u(4), 0, u(1), 0x66000000);
                        pic.addView(m, new LayoutParams(-2, -2, Gravity.CENTER));
                    }
                    TextView check = text("✓", 10, 0xFFFFFFFF, bold);
                    check.setGravity(Gravity.CENTER);
                    GradientDrawable dot = new GradientDrawable();
                    dot.setShape(GradientDrawable.OVAL);
                    dot.setColor(ACCENT);
                    check.setBackground(dot);
                    LayoutParams clp = new LayoutParams(u(17), u(17), Gravity.TOP | Gravity.END);
                    clp.setMargins(0, u(4), u(5), 0);
                    clp.setMarginEnd(u(5));
                    pic.addView(check, clp);
                    card.addView(pic, new LinearLayout.LayoutParams(w, h));
                    TextView l = text(r.names[k], 12.5f, 0, medium);
                    l.setTextColor(colours(tx, tx, tx2));
                    l.setDuplicateParentStateEnabled(true);
                    l.setEllipsize(TextUtils.TruncateAt.END);
                    l.setGravity(Gravity.CENTER);
                    LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(w, -2);
                    llp.topMargin = u(6);
                    card.addView(l, llp);
                    flow.addView(card, new ViewGroup.LayoutParams(w, -2));
                    r.items[k] = card;
                    r.labels[k] = l;
                    r.checks[k] = check;
                    card.setTag(new Lift(pic, 1.08f));
                }
                options = flow;
                break;
            }
            case SWATCHES: {
                Flow flow = new Flow(ctx, u(2), u(2));
                for (int k = 0; k < n; k++) {
                    View v = new View(ctx);
                    v.setBackground(swatch(r.pictures[k]));
                    v.setContentDescription(r.names[k]);
                    flow.addView(v, new ViewGroup.LayoutParams(u(38), u(38)));
                    r.items[k] = v;
                    v.setTag(new Lift(v, 1.22f));
                }
                options = flow;
                break;
            }
            case SEGMENTS: {
                LinearLayout seg = new LinearLayout(ctx);
                seg.setPadding(u(3), u(3), u(3), u(3));
                seg.setBackground(round(chip, 12));
                for (int k = 0; k < n; k++) {
                    TextView t = text(r.names[k], 14, 0, medium);
                    t.setTextColor(colours(ftx, tx, tx2));
                    t.setGravity(Gravity.CENTER);
                    t.setEllipsize(TextUtils.TruncateAt.END);
                    t.setPadding(u(6), 0, u(6), 0);
                    t.setBackground(states(fbg, on, 0, 9));
                    if (r.off(k)) t.setAlpha(0.35f);
                    seg.addView(t, new LinearLayout.LayoutParams(0, u(34), 1f));
                    r.items[k] = t;
                    r.labels[k] = t;
                    t.setTag(new Lift(t, 1.05f));
                }
                options = seg;
                break;
            }
            case CHIPS: {
                Flow flow = new Flow(ctx, u(6), u(6));
                for (int k = 0; k < n; k++) {
                    TextView t = text(r.names[k], 13, 0, medium);
                    t.setTextColor(colours(ftx, tx, tx2));
                    t.setGravity(Gravity.CENTER_VERTICAL);
                    t.setPaddingRelative(u(6), 0, u(12), 0);
                    t.setBackground(states(fbg, on, chip, 16));
                    Drawable d = r.pictures[k];
                    if (d instanceof GradientDrawable) ((GradientDrawable) d).setShape(GradientDrawable.OVAL);
                    d.setBounds(0, 0, u(20), u(20));
                    t.setCompoundDrawablesRelative(d, null, null, null);
                    t.setCompoundDrawablePadding(u(7));
                    flow.addView(t, new ViewGroup.LayoutParams(-2, u(32)));
                    r.items[k] = t;
                    r.labels[k] = t;
                    t.setTag(new Lift(t, 1.07f));
                }
                options = flow;
                break;
            }
            default: {
                LinearLayout wrap = new LinearLayout(ctx);
                TextView b = text(r.names[0], 15, 0, medium);
                b.setTextColor(colours(ftx, tx2, tx2));
                b.setGravity(Gravity.CENTER);
                b.setBackground(states(fbg, chip, chip, 12));
                wrap.addView(b, new LinearLayout.LayoutParams(-1, u(42)));
                r.items[0] = b;
                r.labels[0] = b;
                options = wrap;
            }
        }
        for (View v : r.items) {
            v.setFocusable(true);
            v.setOnFocusChangeListener(this);
        }
        if (r.look != TABS) {
            LinearLayout box = new LinearLayout(ctx);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(u(12), u(9), u(12), u(11));
            box.setClipChildren(false);
            if (r.look != BUTTON) {
                LinearLayout head = new LinearLayout(ctx);
                r.head = text(r.title, 14, tx2, semibold);
                r.head.setEllipsize(TextUtils.TruncateAt.END);
                head.addView(r.head, new LinearLayout.LayoutParams(0, -2, 1f));
                r.value = text("", 14, tx2, medium);
                head.addView(r.value);
                LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
                hlp.bottomMargin = u(8);
                box.addView(head, hlp);
            }
            box.addView(options, new LinearLayout.LayoutParams(-1, -2));
            if (r.note != null) {
                TextView note = text(r.note, 12.5f, tx2, regular);
                note.setSingleLine(false);
                LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-1, -2);
                nlp.topMargin = u(7);
                box.addView(note, nlp);
            }
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
            blp.bottomMargin = u(4);
            list.addView(box, blp);
            r.box = box;
        }
        rows.add(r);
        mark(r);
    }

    private void mark(Row r) {
        for (int k = 0; k < r.items.length; k++) {
            boolean chosen = r.look != BUTTON && r.kind != HIDDEN && k == r.chosen;
            r.items[k].setSelected(chosen);
            if (r.labels[k] != null && r.look != BUTTON) r.labels[k].setTypeface(chosen ? semibold : medium);
            if (r.checks != null) r.checks[k].setVisibility(chosen ? VISIBLE : GONE);
        }
        // The value beside the title, when the choices don't all carry their name.
        if (r.value != null) {
            boolean named = r.look == SWATCHES || r.look == SEGMENTS || r.look == CHIPS || r.kind == DENSITY;
            r.value.setText(named && r.kind != HIDDEN ? r.names[r.chosen] : "");
        }
    }

    private void focus(int row) {
        if (at < rows.size()) plate(rows.get(at), false);
        at = row;
        Row r = rows.get(row);
        plate(r, true);
        r.items[r.look == BUTTON ? 0 : r.chosen].requestFocus();
        if (r.box == null) {
            scroll.smoothScrollTo(0, 0);
            return;
        }
        // The whole row in view, its title and its note too.
        scroll.post(() -> {
            int top = r.box.getTop() - u(8), bottom = r.box.getBottom() + u(14), y = scroll.getScrollY(), h = scroll.getHeight();
            if (top < y) scroll.smoothScrollTo(0, Math.max(0, top));
            else if (bottom > y + h) scroll.smoothScrollTo(0, bottom - h);
        });
    }

    /** The row under the focus sits on a faint plate, its title at full strength. */
    private void plate(Row r, boolean lit) {
        if (r.box == null) return;
        r.box.setBackground(lit ? round(chip, 16) : null);
        if (r.head != null) r.head.setTextColor(lit ? tx : tx2);
        if (r.value != null) r.value.setTextColor(lit ? tx : tx2);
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
                int step = (code == KeyEvent.KEYCODE_DPAD_RIGHT) != (getLayoutDirection() == LAYOUT_DIRECTION_RTL) ? 1 : -1;
                int to = r.chosen + step;
                while (to >= 0 && to < r.names.length && r.off(to)) to += step;
                if (down && r.look != BUTTON && to >= 0 && to < r.names.length) {
                    r.chosen = to;
                    mark(r);
                    r.items[to].requestFocus();
                    if (r.kind != HIDDEN) apply(r, to);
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
                if (!down && (r.kind == RESET || r.kind == HIDDEN)) apply(r, r.chosen);
                return true;
            default:
                return super.dispatchKeyEvent(event);
        }
    }

    // ---- drawing -------------------------------------------------------------------------------

    private TextView text(CharSequence s, float size, int color, Typeface face) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * unit);
        t.setTextColor(color);
        t.setTypeface(face);
        t.setSingleLine(true);
        t.setIncludeFontPadding(false);
        return t;
    }

    /** The focused choice grows a little and rises, as tvOS lifts it. */
    @Override
    public void onFocusChange(View v, boolean has) {
        if (!(v.getTag() instanceof Lift)) return;
        Lift l = (Lift) v.getTag();
        float s = has ? l.scale : 1f, z = has ? u(10) : 0f;
        if (reducedMotion) {
            l.target.setScaleX(s);
            l.target.setScaleY(s);
            l.target.setTranslationZ(z);
        } else {
            l.target.animate().scaleX(s).scaleY(s).translationZ(z).setDuration(300)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(1.6f)).start();
        }
    }

    private static ColorStateList colours(int focused, int selected, int rest) {
        return new ColorStateList(new int[][] {{android.R.attr.state_focused}, {android.R.attr.state_selected}, {}},
                new int[] {focused, selected, rest});
    }

    private GradientDrawable round(int colour, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(colour);
        g.setCornerRadius(u(radius));
        return g;
    }

    /** Focused in the strong colour, chosen in the half-lit one, the others in the rest colour. */
    private StateListDrawable states(int focused, int selected, int rest, float radius) {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[] {android.R.attr.state_focused}, round(focused, radius));
        d.addState(new int[] {android.R.attr.state_selected}, round(selected, radius));
        d.addState(new int[0], round(rest, radius));
        return d;
    }

    /** A card's edge: a hairline, ringed when chosen, ringed in the focus colour when focused. */
    private StateListDrawable ring() {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[] {android.R.attr.state_focused}, edge(u(3), fbg));
        d.addState(new int[] {android.R.attr.state_selected}, edge(u(2), tx));
        d.addState(new int[0], edge(Math.max(1, u(1)), line));
        return d;
    }

    private GradientDrawable edge(int width, int colour) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(u(10));
        g.setStroke(width, colour);
        return g;
    }

    /** A disc of the colour, ringed outside when chosen (in the focus colour when focused). */
    private StateListDrawable swatch(Drawable fill) {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[] {android.R.attr.state_focused}, disc(fill, fbg));
        d.addState(new int[] {android.R.attr.state_selected}, disc(fill, tx));
        d.addState(new int[0], disc(fill, 0));
        return d;
    }

    private Drawable disc(Drawable fill, int ringColour) {
        Drawable inner = fill.getConstantState() != null ? fill.getConstantState().newDrawable().mutate() : fill;
        if (inner instanceof GradientDrawable) {
            ((GradientDrawable) inner).setShape(GradientDrawable.OVAL);
            ((GradientDrawable) inner).setStroke(Math.max(1, u(1)), 0x47FFFFFF);
        }
        GradientDrawable outer = new GradientDrawable();
        outer.setShape(GradientDrawable.OVAL);
        outer.setStroke(u(2), ringColour);
        GradientDrawable gap = new GradientDrawable();
        gap.setShape(GradientDrawable.OVAL);
        gap.setStroke(u(2), ringColour == 0 ? 0 : 0x66000000);
        LayerDrawable d = new LayerDrawable(new Drawable[] {outer, gap, inner});
        d.setLayerInset(1, u(2), u(2), u(2), u(2));
        d.setLayerInset(2, u(4), u(4), u(4), u(4));
        return d;
    }

    private static GradientDrawable flat(int colour) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(colour);
        return g;
    }

    /** The palette as the backdrop draws it: linear along the chosen direction, radial or conic from the top left. */
    private static Drawable gradient(int[] p, int shape, int angle, float size) {
        GradientDrawable g = new GradientDrawable();
        if (shape == 1) {
            g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            g.setGradientCenter(0f, 0f);
            g.setGradientRadius(size);
            g.setColors(new int[] {p[2], p[1], p[0]});
        } else if (shape == 2) {
            g.setGradientType(GradientDrawable.SWEEP_GRADIENT);
            g.setGradientCenter(0f, 0f);
            g.setColors(new int[] {p[0], p[1], p[2], p[0]});
        } else {
            GradientDrawable.Orientation[] o = {GradientDrawable.Orientation.TL_BR, GradientDrawable.Orientation.TOP_BOTTOM,
                    GradientDrawable.Orientation.LEFT_RIGHT, GradientDrawable.Orientation.BL_TR};
            g.setOrientation(o[Math.max(0, Math.min(angle, 3))]);
            g.setColors(new int[] {p[0], p[1], p[2]});
        }
        return g;
    }

    /** A still of each animation, in the palette's colours. */
    private static Drawable animation(int which, int[] p, float size) {
        GradientDrawable g = new GradientDrawable();
        switch (which) {
            case 0:
                g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
                g.setGradientCenter(0.3f, 0.3f);
                g.setGradientRadius(size * 0.75f);
                g.setColors(new int[] {p[2], p[3], p[0]});
                break;
            case 1:
                g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
                g.setGradientRadius(size * 0.6f);
                g.setColors(new int[] {p[2], p[1], p[0]});
                break;
            case 2:
                g.setGradientType(GradientDrawable.SWEEP_GRADIENT);
                g.setColors(new int[] {p[1], p[2], p[3], p[1]});
                break;
            case 3:
                g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
                g.setGradientCenter(0.3f, 0.35f);
                g.setGradientRadius(size * 0.3f);
                g.setColors(new int[] {p[3], p[0]});
                break;
            case 4:
                g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
                g.setGradientRadius(size * 0.35f);
                g.setColors(new int[] {p[2], p[1], p[0]});
                break;
            case 5:
                g.setOrientation(GradientDrawable.Orientation.BL_TR);
                g.setColors(new int[] {p[1], p[0], p[1], p[0]});
                break;
            default:
                g.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
                g.setColors(new int[] {p[2], p[0], p[2], p[0], p[2]});
        }
        return g;
    }

    /** A picture of the theme, small; a dusk sky when the theme has none. */
    private Drawable photo(File file) {
        Bitmap b = file == null ? null : thumbs.get(file);
        if (file != null && b == null && !thumbs.containsKey(file)) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), o);
            o.inSampleSize = 1;
            while (o.outWidth / (o.inSampleSize * 2) >= u(200)) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            b = BitmapFactory.decodeFile(file.getPath(), o);
            thumbs.put(file, b);
        }
        if (b == null) {
            return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0xFF121836, 0xFF3B3F78, 0xFFF2A65A});
        }
        BitmapDrawable d = new BitmapDrawable(getResources(), b);
        d.setFilterBitmap(true);
        return d;
    }

    /**
     * The page behind Home's preview, as tvOS draws it behind its settings: the wallpaper, blurred and veiled. Drawn
     * a few dozen pixels across (the wallpaper, the sky and the backdrop; not the spheres), blurred, then stretched.
     */
    static Drawable behind(ViewGroup root, boolean light) {
        int w = root.getWidth(), h = root.getHeight(), sw = 64, sh = 36;
        Drawable veil = new ColorDrawable(light ? 0x9EF2F2F7 : 0x99000000);
        if (w == 0 || h == 0) return new ColorDrawable(light ? 0xFFD5D8E0 : 0xFF050507);
        Bitmap small;
        try {
            Picture picture = new Picture();
            Canvas c = picture.beginRecording(sw, sh);
            c.drawColor(light ? 0xFFE9EBF0 : 0xFF000000);
            c.scale(sw / (float) w, sh / (float) h);
            Drawable bg = root.getBackground();
            if (bg != null) bg.draw(c);
            for (int i = 0; i < root.getChildCount(); i++) {
                View v = root.getChildAt(i);
                boolean wallpaper = i == 0 && v instanceof ImageView && v.getId() == View.NO_ID;
                if (v.getVisibility() != VISIBLE || !(wallpaper || v.getId() == R.id.sky || v.getId() == R.id.backdrop)) continue;
                c.save();
                c.translate(v.getLeft(), v.getTop());
                v.draw(c);
                c.restore();
            }
            picture.endRecording();
            // A hardware wallpaper bitmap only draws on a hardware canvas: render there, then read the few pixels back.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                small = Bitmap.createBitmap(picture, sw, sh, Bitmap.Config.HARDWARE).copy(Bitmap.Config.ARGB_8888, true);
            } else {
                small = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
                new Canvas(small).drawPicture(picture);
            }
        } catch (RuntimeException e) {
            return new LayerDrawable(new Drawable[] {new ColorDrawable(light ? 0xFFE9EBF0 : 0xFF000000), veil});
        }
        if (small == null) return new ColorDrawable(light ? 0xFFD5D8E0 : 0xFF050507);
        blur(small);
        BitmapDrawable page = new BitmapDrawable(root.getResources(), small);
        page.setFilterBitmap(true);
        ColorMatrix saturate = new ColorMatrix();
        saturate.setSaturation(1.25f);
        page.setColorFilter(new ColorMatrixColorFilter(saturate));
        return new LayerDrawable(new Drawable[] {page, veil});
    }

    private static void blur(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h], tmp = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) {
            box(px, tmp, w, h, 1, w);
            box(tmp, px, h, w, w, 1);
        }
        b.setPixels(px, 0, w, 0, 0, w, h);
    }

    /** A box blur of radius 2 along lines of n pixels, step apart; the lines start stride apart. */
    private static void box(int[] in, int[] out, int n, int lines, int step, int stride) {
        for (int l = 0; l < lines; l++) {
            int base = l * stride;
            for (int i = 0; i < n; i++) {
                int a = 0, r = 0, g = 0, b = 0;
                for (int k = -2; k <= 2; k++) {
                    int c = in[base + Math.max(0, Math.min(n - 1, i + k)) * step];
                    a += c >>> 24;
                    r += (c >> 16) & 0xFF;
                    g += (c >> 8) & 0xFF;
                    b += c & 0xFF;
                }
                out[base + i * step] = (a / 5) << 24 | (r / 5) << 16 | (g / 5) << 8 | b / 5;
            }
        }
    }

    /** The small pictures of the layouts and the appearances: tiles, rows of spheres, half light and half dark. */
    private static final class Thumb extends Drawable {
        static final int GRID = 0, DOTS = 1, SPLIT = 2;
        private final int kind, colour;
        private final int[] rows;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        Thumb(int kind, int[] rows, int colour) {
            this.kind = kind;
            this.rows = rows;
            this.colour = colour;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float w = b.width(), h = b.height();
            canvas.save();
            canvas.translate(b.left, b.top);
            paint.setShader(null);
            if (kind == SPLIT) {
                paint.setColor(0xFF1C1C1E);
                canvas.drawRect(0, 0, w, h, paint);
                path.reset();
                path.moveTo(0, 0);
                path.lineTo(w, 0);
                path.lineTo(0, h);
                path.close();
                paint.setColor(0xFFF2F2F7);
                canvas.drawPath(path, paint);
                canvas.restore();
                return;
            }
            paint.setShader(new LinearGradient(0, 0, w, h, 0xFF2A3350, 0xFF151A2B, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            paint.setColor(colour);
            if (kind == GRID) {
                float cw = w * 0.84f / 3, ch = h * 0.8f / 3, tw = cw * 0.78f, th = ch * 0.7f, r = th * 0.18f;
                for (int y = 0; y < 3; y++) {
                    for (int x = 0; x < 3; x++) {
                        float left = w * 0.08f + x * cw + (cw - tw) / 2, top = h * 0.1f + y * ch + (ch - th) / 2;
                        canvas.drawRoundRect(left, top, left + tw, top + th, r, r, paint);
                    }
                }
            } else {
                int most = 0;
                for (int n : rows) most = Math.max(most, n);
                float cw = w * 0.84f / most, ch = h * 0.8f / rows.length, d = Math.min(cw, ch) * 0.74f;
                for (int y = 0; y < rows.length; y++) {
                    float start = (w - rows[y] * cw) / 2, cy = h * 0.1f + (y + 0.5f) * ch;
                    for (int x = 0; x < rows[y]; x++) canvas.drawCircle(start + (x + 0.5f) * cw, cy, d / 2, paint);
                }
            }
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
            paint.setColorFilter(filter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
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

        private static int spec(int size, int max) {
            return size >= 0 ? MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)
                    : MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec), max = width - getPaddingLeft() - getPaddingRight();
            int x = 0, y = 0, line = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                LayoutParams lp = c.getLayoutParams();
                c.measure(spec(lp.width, max), lp.height >= 0 ? spec(lp.height, 0)
                        : MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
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
