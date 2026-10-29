package com.gathin.tvhome;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Launcher settings > Wallpaper, after Apple TV's settings: the wallpaper as Home will show it on the left, its choices
 * on the right. One wallpaper at a time: a photo from the theme, a colour, a gradient or an animation, each with its own
 * rows. Every choice applies at once and Back keeps it; Home rebuilds when it comes back. "Theme default" forgets them.
 */
public final class WallpaperActivity extends Activity {
    private static final String[] ARROWS = {"↘", "↓", "→", "↗"};

    private SharedPreferences choices;
    private LinearLayout list;
    private Backdrop backdrop;
    private ImageView photo;
    private List<File> images;
    private boolean light;
    private float dp;

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));   // locale
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        dp = getResources().getDisplayMetrics().density;
        choices = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        File dir = Config.dir(this);
        images = new ArrayList<>(WallpaperRotation.images(dir == null ? null : new File(dir, "wallpapers")));
        File single = dir == null ? null : new File(dir, Config.WALLPAPER_NAME);
        if (single != null && single.isFile()) images.add(0, single);

        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(0xFF101419);
        int pad = px(56);
        root.setPadding(pad, px(40), pad, px(32));
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText(R.string.wallpaper_label);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTextColor(0xFFFFFFFF);
        left.addView(title);
        // The preview: Home's proportions with rounded corners.
        FrameLayout frame = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable corners = new android.graphics.drawable.GradientDrawable();
        corners.setColor(0xFF000000);
        corners.setCornerRadius(px(16));
        frame.setBackground(corners);
        frame.setClipToOutline(true);
        photo = new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(photo, new FrameLayout.LayoutParams(-1, -1));
        backdrop = new Backdrop(this);
        frame.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(px(400), px(225));
        fp.topMargin = px(28);
        left.addView(frame, fp);
        root.addView(left, new LinearLayout.LayoutParams(-2, -1));

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(px(8), px(56), px(8), px(24));
        scroll.addView(list);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, -1, 1f);
        sp.setMarginStart(px(48));
        root.addView(scroll, sp);
        setContentView(root);
        light = Config.load(this).light;
        refresh(null);
        if (light) {
            root.setBackgroundColor(0xFFF2F2F7);
            title.setTextColor(Appearance.INK);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        backdrop.setRunning(true);
    }

    @Override
    protected void onStop() {
        super.onStop();
        backdrop.setRunning(false);
    }

    private int px(float value) {
        return Math.round(value * dp);
    }

    private String style() {
        String s = choices.getString(Config.BG_STYLE_KEY, Backdrop.STYLES[0]);
        for (String known : Backdrop.STYLES) if (known.equals(s)) return s;
        return Backdrop.STYLES[0];
    }

    /** The rows for the style in force, then the preview; focusKey is the row to keep the focus on. */
    private void refresh(String focusKey) {
        list.removeAllViews();
        String style = style();
        int styleIndex = java.util.Arrays.asList(Backdrop.STYLES).indexOf(style);
        String[] styles = getResources().getStringArray(R.array.wp_styles);
        row("style", R.string.wp_style, styles[styleIndex]);
        switch (style) {
            case "photo": {
                String chosen = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
                row("photo", styles[0], chosen == null ? getString(R.string.wallpaper_theme_default)
                        : "none".equals(chosen) ? getString(R.string.wallpaper_none) : chosen);
                break;
            }
            case "color":
                row("bg_colour", styles[1], value(R.array.wp_colours, "bg_colour", 0));
                break;
            case "gradient":
                row("bg_palette", R.string.wp_palette, value(R.array.wp_palettes, "bg_palette", 0));
                row("bg_shape", R.string.wp_shape, value(R.array.wp_shapes, "bg_shape", 0));
                row("bg_angle", R.string.wp_direction, ARROWS[Backdrop.Spec.pick(choices, "bg_angle", 4, 0)]);
                break;
            default:
                row("bg_animation", R.string.wp_animation, value(R.array.wp_animations, "bg_animation", 0));
                row("bg_palette", R.string.wp_palette, value(R.array.wp_palettes, "bg_palette", 0));
                row("bg_speed", R.string.wp_speed, value(R.array.wp_speeds, "bg_speed", 1));
        }
        row("bg_dim", R.string.wp_dim, Backdrop.Spec.pick(choices, "bg_dim", 4, 0) * 20 + " %");
        row("reset", getString(R.string.wallpaper_theme_default), null);
        if (light) LauncherSettingsActivity.lighten(list);
        View focus = focusKey == null ? list.getChildAt(0) : list.findViewWithTag(focusKey);
        if (focus != null) focus.requestFocus();
        preview();
    }

    private String value(int array, String key, int fallback) {
        String[] values = getResources().getStringArray(array);
        return values[Backdrop.Spec.pick(choices, key, values.length, fallback)];
    }

    private void row(String key, int label, String value) {
        row(key, getString(label), value);
    }

    private void row(String key, String label, String value) {
        TextView row = new TextView(this, null, 0, R.style.SettingsRow);
        row.setTag(key);
        row.setText(value == null ? label : getString(R.string.wp_row, label, value));
        row.setFocusable(true);
        row.setOnClickListener(v -> {
            next(key);
            // Home rebuilds with it when it comes back, as for every Launcher settings choice.
            choices.edit().putLong(Config.SETTINGS_REVISION_KEY, choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
            refresh(key);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, px(52));
        lp.topMargin = px(10);
        list.addView(row, lp);
    }

    /** The row's next value, round again after the last. */
    private void next(String key) {
        SharedPreferences.Editor edit = choices.edit();
        switch (key) {
            case "style": {
                int i = java.util.Arrays.asList(Backdrop.STYLES).indexOf(style());
                edit.putString(Config.BG_STYLE_KEY, Backdrop.STYLES[(i + 1) % Backdrop.STYLES.length]);
                break;
            }
            case "photo": {
                // Each picture of the theme, then none, then the theme's own choice.
                String chosen = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
                int i = -1;
                for (int k = 0; k < images.size(); k++) if (images.get(k).getName().equals(chosen)) i = k;
                if (chosen == null) edit.putString(Config.WALLPAPER_CHOICE_KEY, images.isEmpty() ? "none" : images.get(0).getName());
                else if ("none".equals(chosen)) edit.remove(Config.WALLPAPER_CHOICE_KEY);
                else edit.putString(Config.WALLPAPER_CHOICE_KEY, i + 1 < images.size() ? images.get(i + 1).getName() : "none");
                break;
            }
            case "reset":
                for (String k : new String[] {Config.BG_STYLE_KEY, Config.WALLPAPER_CHOICE_KEY, "bg_colour", "bg_palette",
                        "bg_shape", "bg_angle", "bg_animation", "bg_speed", "bg_dim", "bg_grain"}) edit.remove(k);
                break;
            default: {
                int count = "bg_colour".equals(key) ? Backdrop.COLOURS.length : "bg_palette".equals(key) ? Backdrop.PALETTES.length
                        : "bg_shape".equals(key) || "bg_speed".equals(key) ? 3 : "bg_animation".equals(key)
                        ? Backdrop.ANIMATIONS.length : 4;
                edit.putInt(key, (Backdrop.Spec.pick(choices, key, count, "bg_speed".equals(key) ? 1 : 0) + 1) % count);
            }
        }
        // Choosing anything here makes the page's style the one in force.
        if (!"reset".equals(key) && !choices.contains(Config.BG_STYLE_KEY) && !"style".equals(key)) {
            edit.putString(Config.BG_STYLE_KEY, style());
        }
        edit.apply();
    }

    /** What Home will draw: the backdrop when one is on, else the first picture. */
    private void preview() {
        Config config = Config.load(this);
        backdrop.setSpec(config.backdrop, config.reducedMotion);
        File picture = config.backdrop.on() || config.wallpapers.isEmpty() ? null : config.wallpapers.get(0);
        if (picture == null) {
            photo.setImageDrawable(null);
            return;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 4;
        photo.setImageBitmap(BitmapFactory.decodeFile(picture.getPath(), options));
    }
}
