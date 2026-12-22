package com.gathin.tvhome;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.database.ContentObserver;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/**
 * Control Center, the panel the remote's Settings button (HomeKeyService) and Home's Settings pill open when
 * {@code settings_key_panel} is on: a column of separate glass bubbles at the right edge, over Home or whatever app
 * is playing, the way macOS lays out its own. Capsules for the connections, round buttons for one-press switches,
 * a wide capsule for the sound. It slides down and fades in, and back up when it closes. Translucent and in a task
 * of its own, so the app behind keeps running and Back returns to it. Pressing Settings again closes it.
 *
 * control_center_size picks compact (round buttons only, the focused one's name on top), medium or large.
 *
 * A bubble shows only what it reads on the TV, and follows it while the panel is up: the network, Bluetooth, the
 * volume and mute. Volume and mute go through the same path as the remote's own keys (AudioManager.adjustVolume, the
 * most relevant stream through the media sessions), which is the one the TV's speakers and an HDMI-CEC sound bar follow. Everything Android keeps for itself (Wi-Fi,
 * Bluetooth, the picture) opens its own settings screen; AirPlay, the sleep timer and Home Assistant open their
 * add-on, and carry an "install" badge while it is missing. Dark or light follows the launcher's appearance; its
 * button goes round automatic, light and dark for the whole launcher, and says which in a toast.
 */
public final class QuickSettingsActivity extends Activity {
    private static final String PKG_AIRPLAY = "io.github.maxhayim.airplaystatus";
    private static final String PKG_TIMER = "io.github.luyzfernando08.sleeptimer";
    private static final String PKG_HOME = "io.github.maxhayim.smarthome";
    // Hidden AudioManager broadcasts; the system sends them whenever a stream's volume or mute changes.
    private static final String VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    private static final String MUTE_CHANGED = "android.media.STREAM_MUTE_CHANGED_ACTION";

    private static final int ACCENT = 0xFF0A84FF;
    private static final int ADDON = 0xFFF5A524;

    private float density;
    private Config config;
    private boolean light;
    /** The firmware blurs what is behind the panel; without it the glass is made more opaque to stay readable. */
    private boolean blurred;
    private boolean compact;
    // Sizes, in dp and sp, set from control_center_size.
    private int cell, gap, chipDp, capIconDp, roundIconDp;
    private float titleSp, statusSp;
    private AudioManager audio;
    private ConnectivityManager connectivity;
    private final ArrayList<View> tiles = new ArrayList<>();
    /** Compact only: the name of the focused button, above the grid. */
    private TextView header;
    private SoundBubble sound;
    /** The TV state the panel was last built from; a change rebuilds it. */
    private String shown;
    private ConnectivityManager.NetworkCallback network;
    private ContentObserver bluetooth;
    private final BroadcastReceiver volume = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (sound != null) sound.invalidate();
            refresh();
        }
    };

    // The two looks; set by applyLook().
    private int fill, fillFocused, fg, sub, chip, glyph;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));   // locale
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        density = getResources().getDisplayMetrics().density;
        audio = getSystemService(AudioManager.class);
        connectivity = getApplicationContext().getSystemService(ConnectivityManager.class);
        config = Config.load(this);
        light = config.light;
        sizes(config.controlCenterSize);

        // The window is the column of bubbles, top right. Everything behind it is dimmed and, where the firmware
        // allows window blur (Android 12 and later), blurred, which is what the bubbles' glass shows through.
        Window window = getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        WindowManager.LayoutParams lp = window.getAttributes();
        lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        lp.gravity = Gravity.TOP | (getResources().getBoolean(R.bool.rtl_menu_bar) ? Gravity.START : Gravity.END);
        lp.x = px(20);
        lp.y = px(10);
        blurred = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && getWindowManager().isCrossWindowBlurEnabled();
        lp.flags |= WindowManager.LayoutParams.FLAG_DIM_BEHIND;
        lp.dimAmount = blurred ? 0.35f : 0.5f;
        if (blurred && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            lp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
            lp.setBlurBehindRadius(px(18));
        }
        window.setAttributes(lp);

        build(null);
        cascadeIn();
    }

    private void sizes(String size) {
        compact = "compact".equals(size);
        boolean large = "large".equals(size);
        cell = large ? 60 : compact ? 44 : 50;
        gap = large ? 10 : 8;
        chipDp = large ? 38 : 32;
        capIconDp = large ? 20 : 17;
        roundIconDp = large ? 24 : compact ? 19 : 21;
        titleSp = large ? 13 : 11.5f;
        statusSp = large ? 11 : 9.5f;
    }

    /** Volume, mute, the network and Bluetooth are followed while the panel is up. */
    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(VOLUME_CHANGED);
        filter.addAction(MUTE_CHANGED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(volume, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(volume, filter);
        }
        if (connectivity != null) {
            network = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network n) {
                    runOnUiThread(QuickSettingsActivity.this::refresh);
                }

                @Override
                public void onLost(Network n) {
                    runOnUiThread(QuickSettingsActivity.this::refresh);
                }

                @Override
                public void onCapabilitiesChanged(Network n, NetworkCapabilities caps) {
                    runOnUiThread(QuickSettingsActivity.this::refresh);
                }
            };
            try {
                connectivity.registerDefaultNetworkCallback(network);
            } catch (RuntimeException e) {
                network = null;
            }
        }
        bluetooth = new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override
            public void onChange(boolean selfChange) {
                refresh();
            }
        };
        getContentResolver().registerContentObserver(Settings.Global.getUriFor(Settings.Global.BLUETOOTH_ON), false, bluetooth);
        refresh();
    }

    @Override
    protected void onStop() {
        super.onStop();
        unregisterReceiver(volume);
        if (network != null) {
            try {
                connectivity.unregisterNetworkCallback(network);
            } catch (RuntimeException ignored) {
                // Already gone.
            }
            network = null;
        }
        if (bluetooth != null) getContentResolver().unregisterContentObserver(bluetooth);
        bluetooth = null;
    }

    /** Settings pressed again while the panel is up. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        finish();
    }

    /** Anything else taking the screen (Home, an app, a screensaver) closes the panel. */
    @Override
    @SuppressWarnings("deprecation")
    protected void onPause() {
        super.onPause();
        if (!isFinishing()) {
            finish();
            overridePendingTransition(0, 0);
        }
    }

    // ---- layout ----------------------------------------------------------------------------------

    private void applyLook() {
        if (light) {
            fill = blurred ? 0xC2F6F6FA : 0xF0F6F6FA;
            fillFocused = 0xF2FFFFFF;
            fg = 0xFF111114;
            sub = 0x99111114;
            chip = 0x14000000;
            glyph = 0xFF3A3A40;
        } else {
            fill = blurred ? 0x9E3A3A40 : 0xEB2C2C31;
            fillFocused = blurred ? 0xD9606068 : 0xF5505058;
            fg = 0xFFFFFFFF;
            sub = 0x9EFFFFFF;
            chip = 0x24FFFFFF;
            glyph = 0xFFD9D9DE;
        }
    }

    /** The TV state the bubbles show; when it changes the panel is rebuilt, keeping the focus where it was. */
    private String state() {
        return net() + "|" + bluetoothOn() + "|" + muted() + "|" + light + "|" + volumeFixed();
    }

    private void refresh() {
        if (isFinishing() || state().equals(shown)) return;
        View focused = getCurrentFocus();
        build(focused != null && focused.getTag() instanceof String ? (String) focused.getTag() : null);
    }

    /** Builds the column; focusTag, when not null, is the bubble to focus afterwards (after a dark/light switch). */
    private void build(String focusTag) {
        applyLook();
        tiles.clear();
        header = null;
        sound = null;
        shown = state();
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(4);
        grid.setClipChildren(false);
        grid.setClipToPadding(false);
        // Room for a focused bubble to grow and cast its shadow without being cut off.
        grid.setPadding(px(12), px(12), px(12), px(16));
        sound = new SoundBubble(this);

        if (compact) {
            header = label("", 12, true);
            header.setGravity(Gravity.CENTER);
            header.setBackground(bubble(true));
            header.setTextColor(fg);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(0, 1), GridLayout.spec(0, 4, GridLayout.FILL));
            lp.height = px(28);
            lp.setMargins(px(gap) / 2, 0, px(gap) / 2, px(gap));
            grid.addView(header, lp);
            View[][] rows = {
                {wifi(false), bt(false), airplay(false), cast()},
                {mute(), mode(), sleep(false), inputs()},
                null,
                {home(), picture(), timer(), tvSettings()}
            };
            for (int r = 0; r < rows.length; r++) {
                if (rows[r] == null) {
                    place(grid, sound, r + 1, 0, 1, 4);
                    continue;
                }
                for (int c = 0; c < 4; c++) place(grid, rows[r][c], r + 1, c, 1, 1);
            }
        } else {
            place(grid, wifi(true), 0, 0, 1, 2);
            place(grid, media(), 0, 2, 2, 2);
            place(grid, bt(true), 1, 0, 1, 2);
            place(grid, airplay(true), 2, 0, 1, 2);
            place(grid, cast(), 2, 2, 1, 1);
            place(grid, timer(), 2, 3, 1, 1);
            place(grid, mode(), 3, 0, 1, 1);
            place(grid, sleep(true), 3, 1, 1, 2);
            place(grid, inputs(), 3, 3, 1, 1);
            place(grid, sound, 4, 0, 1, 4);
            place(grid, home(), 5, 0, 1, 1);
            place(grid, picture(), 5, 1, 1, 1);
            place(grid, tvSettings(), 5, 2, 1, 1);
            // Through Home, so it rebuilds with the new choices when Launcher settings closes.
            place(grid, round(CcIcon.LAUNCHER, getString(R.string.launcher_settings), false, false, "launcher",
                    v -> openAndClose(new Intent(this, MainActivity.class).setAction(MainActivity.ACTION_LAUNCHER_SETTINGS))),
                    5, 3, 1, 1);
        }

        setContentView(grid);
        View first = grid.findViewWithTag("wifi");
        View focus = focusTag == null ? first : grid.findViewWithTag(focusTag);
        (focus != null ? focus : first).requestFocus();
    }

    // ---- the bubbles -----------------------------------------------------------------------------

    private View wifi(boolean pill) {
        int net = net();
        String status = getString(net == 2 ? R.string.cc_ethernet : net == 1 ? R.string.cc_connected : R.string.cc_offline);
        View.OnClickListener open = v -> openAndClose(SystemSettings.intent(this, Settings.ACTION_WIFI_SETTINGS));
        return pill ? capsule(CcIcon.WIFI, getString(R.string.cc_wifi), status, net > 0, false, "wifi", open)
                : round(CcIcon.WIFI, getString(R.string.cc_wifi) + " · " + status, net > 0, false, "wifi", open);
    }

    private View bt(boolean pill) {
        boolean on = bluetoothOn();
        String status = getString(on ? R.string.cc_on : R.string.cc_off);
        View.OnClickListener open = v -> openAndClose(SystemSettings.intent(this, Settings.ACTION_BLUETOOTH_SETTINGS));
        return pill ? capsule(CcIcon.BLUETOOTH, getString(R.string.cc_bluetooth), status, on, false, "bt", open)
                : round(CcIcon.BLUETOOTH, getString(R.string.cc_bluetooth) + " · " + status, on, false, "bt", open);
    }

    /** AirPlay Status shows nothing the panel can read, so the bubble only says whether the add-on is there. */
    private View airplay(boolean pill) {
        boolean missing = !installed(PKG_AIRPLAY);
        String status = getString(missing ? R.string.cc_addon_install : R.string.cc_open);
        View.OnClickListener open = v -> openAddon(PKG_AIRPLAY, "AirPlay Status");
        return pill ? capsule(CcIcon.AIRPLAY, getString(R.string.cc_airplay), status, false, missing, "airplay", open)
                : round(CcIcon.AIRPLAY, getString(R.string.cc_airplay) + " · " + status, false, missing, "airplay", open);
    }

    private View cast() {
        return round(CcIcon.CAST, getString(R.string.cc_cast), false, false, "cast",
                v -> openAndClose(SystemSettings.intent(this, Settings.ACTION_CAST_SETTINGS)));
    }

    private View timer() {
        return addonRound(CcIcon.TIMER, R.string.cc_timer, "timer", PKG_TIMER, "Sleep Timer");
    }

    private View home() {
        return addonRound(CcIcon.HOME, R.string.cc_home, "home", PKG_HOME, "Smart Home");
    }

    private View addonRound(String icon, int name, String tag, String pkg, String addon) {
        boolean missing = !installed(pkg);
        String description = missing ? getString(name) + " · " + getString(R.string.cc_addon_install) : getString(name);
        return round(icon, description, false, missing, tag, v -> openAddon(pkg, addon));
    }

    /** Automatic, light or dark for the whole launcher; Home rebuilds behind the panel, and a toast names the mode. */
    private View mode() {
        String mode = Appearance.chosenMode(this, config.appearanceMode);
        return round(CcIcon.CONTRAST, getString(R.string.appearance_state, modeName(mode)), light, false, "mode", v -> {
            String next = Appearance.next(Appearance.chosenMode(this, config.appearanceMode));
            getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE).edit().putString(Appearance.KEY, next).apply();
            light = Appearance.light(this, config);
            Toast.makeText(this, getString(R.string.appearance_state, modeName(next)), Toast.LENGTH_SHORT).show();
            build("mode");
        });
    }

    private String modeName(String mode) {
        return getString(Appearance.AUTO.equals(mode) ? R.string.appearance_auto_label
                : Appearance.LIGHT.equals(mode) ? R.string.appearance_light : R.string.appearance_dark);
    }

    private View mute() {
        boolean muted = muted();
        return round(CcIcon.MUTE, getString(muted ? R.string.cc_muted : R.string.cc_sound_on), muted, false, "mute",
                v -> adjust(AudioManager.ADJUST_TOGGLE_MUTE));
    }

    private View sleep(boolean pill) {
        View.OnClickListener open = v -> { RemoteKeys.launch(this, "screensaver"); finish(); };
        return pill ? capsule(CcIcon.MOON, getString(R.string.cc_screensaver), null, false, false, "sleep", open)
                : round(CcIcon.MOON, getString(R.string.cc_screensaver), false, false, "sleep", open);
    }

    private View inputs() {
        return round(CcIcon.INPUT, getString(R.string.cc_inputs), false, false, "inputs",
                v -> { RemoteKeys.launch(this, RemoteKeys.INPUTS); finish(); });
    }

    private View picture() {
        return round(CcIcon.PICTURE, getString(R.string.cc_picture), false, false, "picture",
                v -> openAndClose(SystemSettings.displayIntent(this)));
    }

    private View tvSettings() {
        return round(CcIcon.SLIDERS, getString(R.string.cc_tv_settings), false, false, "settings",
                v -> openAndClose(SystemSettings.intent(this, Settings.ACTION_SETTINGS)));
    }

    /** A pill: an icon in a round chip (white with an accent glyph when on), a title and a status line. */
    private View capsule(String icon, String title, String status, boolean on, boolean missing, String tag,
                         View.OnClickListener action) {
        LinearLayout tile = new LinearLayout(this);
        tile.setTag(tag);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(px(8), 0, px(10), 0);
        tile.setBackground(bubble(true));
        FrameLayout chipView = new FrameLayout(this);
        chipView.setDuplicateParentStateEnabled(true);
        chipView.setBackground(oval(on ? 0xFFFFFFFF : chip));
        ImageView image = new ImageView(this);
        image.setImageDrawable(CcIcon.of(icon));
        image.setImageTintList(ColorStateList.valueOf(on ? ACCENT : glyph));
        if (missing) image.setImageAlpha(140);
        chipView.addView(image, new FrameLayout.LayoutParams(px(capIconDp), px(capIconDp), Gravity.CENTER));
        if (missing) chipView.addView(badge(14), new FrameLayout.LayoutParams(px(14), px(14), Gravity.BOTTOM | Gravity.END));
        tile.addView(chipView, new LinearLayout.LayoutParams(px(chipDp), px(chipDp)));
        LinearLayout lines = new LinearLayout(this);
        lines.setOrientation(LinearLayout.VERTICAL);
        lines.setDuplicateParentStateEnabled(true);
        lines.addView(label(title, titleSp, true));
        if (status != null) {
            TextView line = label(status, statusSp, false);
            if (missing) line.setTextColor(ADDON);
            lines.addView(line);
        }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p.setMarginStart(px(8));
        tile.addView(lines, p);
        tile.setContentDescription(status == null ? title : title + " · " + status);
        tile.setOnClickListener(action);
        interactive(tile, 1.06f);
        return tile;
    }

    /** A round button; on, it is a white disc with a dark glyph. missing: an orange "install" badge. */
    private View round(String icon, String description, boolean on, boolean missing, String tag, View.OnClickListener action) {
        FrameLayout button = new FrameLayout(this);
        button.setTag(tag);
        button.setContentDescription(description);
        button.setBackground(on ? solidBubble() : bubble(true));
        ImageView image = new ImageView(this);
        image.setImageDrawable(CcIcon.of(icon));
        image.setDuplicateParentStateEnabled(true);
        image.setImageTintList(on ? ColorStateList.valueOf(0xFF111114) : states(light ? 0xFF111114 : 0xFFFFFFFF, glyph));
        if (missing) image.setImageAlpha(140);
        button.addView(image, new FrameLayout.LayoutParams(px(roundIconDp), px(roundIconDp), Gravity.CENTER));
        if (missing) {
            int size = compact ? 15 : 17;
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(px(size), px(size), Gravity.BOTTOM | Gravity.END);
            lp.setMargins(0, 0, px(2), px(2));
            button.addView(badge(size), lp);
        }
        button.setOnClickListener(action);
        interactive(button, 1.1f);
        return button;
    }

    /** The orange disc with a down arrow on a bubble whose add-on is not installed. */
    private View badge(int sizeDp) {
        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(oval(ADDON));
        ImageView arrow = new ImageView(this);
        arrow.setImageDrawable(CcIcon.of(CcIcon.DOWNLOAD));
        arrow.setImageTintList(ColorStateList.valueOf(0xFF1F1400));
        int inner = Math.round(sizeDp * 0.62f);
        badge.addView(arrow, new FrameLayout.LayoutParams(px(inner), px(inner), Gravity.CENTER));
        return badge;
    }

    private View media() {
        LinearLayout tile = new LinearLayout(this);
        tile.setTag("media");
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(px(12), px(12), px(12), px(10));
        tile.setBackground(bubble(false));
        View art = new View(this);
        art.setDuplicateParentStateEnabled(true);
        GradientDrawable artBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xFF3A1C71, 0xFFD76D77, 0xFFFFAF7B});
        artBg.setCornerRadius(px(9));
        art.setBackground(artBg);
        tile.addView(art, new LinearLayout.LayoutParams(px(chipDp), px(chipDp)));
        LinearLayout lines = new LinearLayout(this);
        lines.setOrientation(LinearLayout.VERTICAL);
        lines.setDuplicateParentStateEnabled(true);
        lines.addView(label(getString(R.string.cc_media), titleSp, true));
        lines.addView(label(getString(R.string.cc_play_pause), statusSp, false));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lp.topMargin = px(6);
        tile.addView(lines, lp);
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        controls.setDuplicateParentStateEnabled(true);
        for (String icon : new String[] {CcIcon.PLAY, CcIcon.PAUSE}) {
            ImageView image = new ImageView(this);
            image.setImageDrawable(CcIcon.of(icon));
            image.setDuplicateParentStateEnabled(true);
            image.setImageTintList(states(light ? 0xFF111114 : 0xFFFFFFFF, sub));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(px(capIconDp), px(capIconDp));
            p.setMargins(px(8), 0, px(8), 0);
            controls.addView(image, p);
        }
        tile.addView(controls);
        tile.setContentDescription(getString(R.string.cc_play_pause));
        tile.setOnClickListener(v -> {
            if (audio == null) return;
            long now = SystemClock.uptimeMillis();
            audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0));
            audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0));
        });
        interactive(tile, 1.05f);
        return tile;
    }

    /** Focusable, clickable, raised a little, and grows with a slight overshoot while focused. */
    private void interactive(View view, float scale) {
        view.setFocusable(true);
        view.setClickable(true);
        view.setElevation(px(3));
        view.setOnFocusChangeListener((v, has) -> {
            v.animate().scaleX(has ? scale : 1f).scaleY(has ? scale : 1f).translationZ(has ? px(10) : 0)
                    .setDuration(280).setInterpolator(new OvershootInterpolator(1.5f)).start();
            if (has && header != null) header.setText(v.getContentDescription());
            v.invalidate();
        });
        tiles.add(view);
    }

    private TextView label(String text, float sp, boolean strong) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        label.setTypeface(UiFont.get(this, strong ? R.string.font_medium : R.string.font_regular));
        label.setTextColor(states(light ? 0xFF111114 : 0xFFFFFFFF, strong ? fg : sub));
        label.setDuplicateParentStateEnabled(true);
        label.setSingleLine(true);
        return label;
    }

    private void place(GridLayout grid, View view, int row, int col, int rowSpan, int colSpan) {
        GridLayout.LayoutParams p = new GridLayout.LayoutParams(
                GridLayout.spec(row, rowSpan, GridLayout.FILL), GridLayout.spec(col, colSpan, GridLayout.FILL));
        p.width = px(colSpan * cell + (colSpan - 1) * gap);
        p.height = px(rowSpan * cell + (rowSpan - 1) * gap);
        int half = px(gap) / 2;
        p.setMargins(half, half, half, half);
        grid.addView(view, p);
    }

    /** The bubbles drop into place one after another, 26ms apart, while the window slides in. */
    private void cascadeIn() {
        for (int i = 0; i < tiles.size(); i++) {
            View tile = tiles.get(i);
            tile.setAlpha(0f);
            tile.setTranslationY(-px(10));
            tile.animate().alpha(1f).translationY(0f).setStartDelay(60 + i * 26L).setDuration(280)
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    /** The glass of a bubble, brighter while focused. pill: fully rounded ends; else 26dp corners. */
    private Drawable bubble(boolean pill) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_focused}, new Glass(fillFocused, true, pill));
        states.addState(new int[0], new Glass(fill, false, pill));
        return states;
    }

    /** A round button that is on: a white disc, with the glass rim kept. */
    private Drawable solidBubble() {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_focused}, new Glass(0xFFFFFFFF, true, true));
        states.addState(new int[0], new Glass(0xFFF2F2F5, false, true));
        return states;
    }

    // ---- state and actions -----------------------------------------------------------------------

    /** 0 offline, 1 online (Wi-Fi or another network), 2 on Ethernet. */
    private int net() {
        if (connectivity == null) return 0;
        NetworkCapabilities caps = connectivity.getNetworkCapabilities(connectivity.getActiveNetwork());
        if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return 0;
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ? 2 : 1;
    }

    /** Read from the global setting, which needs no Bluetooth permission. */
    private boolean bluetoothOn() {
        return Settings.Global.getInt(getContentResolver(), Settings.Global.BLUETOOTH_ON, 0) != 0;
    }

    private boolean muted() {
        return audio != null && audio.isStreamMute(AudioManager.STREAM_MUSIC);
    }

    /** The TV hands its volume to another device (an HDMI-CEC sound bar or receiver); its own level means nothing. */
    private boolean volumeFixed() {
        return audio != null && audio.isVolumeFixed();
    }

    /** Raise, lower or toggle mute the way the remote's volume keys do, so the TV and HDMI-CEC follow. */
    private void adjust(int direction) {
        if (audio == null) return;
        audio.adjustVolume(direction, 0);
        if (sound != null) sound.invalidate();
    }

    private boolean installed(String pkg) {
        return getPackageManager().getLeanbackLaunchIntentForPackage(pkg) != null
                || getPackageManager().getLaunchIntentForPackage(pkg) != null;
    }

    private void openAndClose(Intent target) {
        try {
            startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_SHORT).show();
            return;
        }
        finish();
    }

    private void openAddon(String pkg, String name) {
        Intent open = getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
        if (open == null) open = getPackageManager().getLaunchIntentForPackage(pkg);
        if (open == null) {
            Toast.makeText(this, getString(R.string.cc_addon_missing, name), Toast.LENGTH_SHORT).show();
            return;
        }
        openAndClose(open);
    }

    private static ColorStateList states(int focused, int normal) {
        return new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}}, new int[] {focused, normal});
    }

    private static Drawable oval(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    private int px(float dp) {
        return Math.round(dp * density);
    }

    /**
     * Glass: a translucent fill, a rim lit from the top left and, more softly, the bottom right, and a fine
     * highlight along the top. Gives its rounded shape as the outline, so elevation casts a matching shadow.
     */
    private final class Glass extends Drawable {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final boolean focused, pill;

        Glass(int color, boolean focused, boolean pill) {
            this.focused = focused;
            this.pill = pill;
            fillPaint.setColor(color);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(Math.max(1f, density * (focused ? 1.6f : 1.2f)));
        }

        private float radius() {
            Rect b = getBounds();
            return pill ? Math.min(b.width(), b.height()) / 2f : px(26);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            int bright = light ? 0xFFFFFFFF : (focused ? 0xFFFFFFFF : 0x99FFFFFF);
            int soft = light ? 0x80FFFFFF : (focused ? 0x40FFFFFF : 0x10FFFFFF);
            int far = light ? 0xCCFFFFFF : (focused ? 0xB3FFFFFF : 0x40FFFFFF);
            rim.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                    new int[] {bright, soft, soft, far}, new float[] {0f, 0.38f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(Canvas canvas) {
            float r = radius();
            box.set(getBounds());
            canvas.drawRoundRect(box, r, r, fillPaint);
            float inset = rim.getStrokeWidth() / 2f;
            box.inset(inset, inset);
            canvas.drawRoundRect(box, r - inset, r - inset, rim);
        }

        @Override
        public void getOutline(Outline outline) {
            outline.setRoundRect(getBounds(), radius());
            outline.setAlpha(0.6f);
        }

        @Override
        public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
            fillPaint.setColorFilter(filter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /**
     * The wide sound capsule: "Volume" with the level ("24 / 60") or "Muted", the speaker and a thin level line.
     * Left and Right step the volume at once, OK mutes or unmutes; the line follows the remote's keys too.
     */
    private final class SoundBubble extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final Drawable speaker, speakerMuted;

        SoundBubble(Context context) {
            super(context);
            setTag("volume");
            setContentDescription(getString(R.string.cc_volume));
            setBackground(bubble(true));
            speaker = CcIcon.of(CcIcon.VOLUME);
            speakerMuted = CcIcon.of(CcIcon.MUTE);
            paint.setTypeface(UiFont.get(context, R.string.font_medium));
            interactive(this, compact ? 1.03f : 1.04f);
            setOnClickListener(v -> adjust(AudioManager.ADJUST_TOGGLE_MUTE));
        }

        @Override
        public boolean onKeyDown(int keyCode, KeyEvent event) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                adjust(keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER);
                return true;
            }
            return super.onKeyDown(keyCode, event);
        }

        private float level() {
            if (audio == null) return 0f;
            int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            return max <= 0 ? 0f : audio.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) max;
        }

        private String value(boolean muted) {
            if (muted) return getString(R.string.cc_muted);
            if (audio == null || volumeFixed()) return getString(R.string.cc_external);
            return getString(R.string.cc_volume_value, audio.getStreamVolume(AudioManager.STREAM_MUSIC),
                    audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        }

        private float sp(float sp) {
            return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, getResources().getDisplayMetrics());
        }

        @Override
        protected void onDraw(Canvas canvas) {
            boolean focused = isFocused();
            boolean muted = muted();
            int text = focused ? (light ? 0xFF111114 : 0xFFFFFFFF) : fg;
            float pad = px(compact ? 14 : 18);
            float top = px(compact ? 16 : 22);
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(sp(compact ? 11.5f : titleSp));
            paint.setColor(text);
            canvas.drawText(getString(R.string.cc_volume), pad, top, paint);
            paint.setTextAlign(Paint.Align.RIGHT);
            paint.setTextSize(sp(compact ? 10.5f : statusSp + 0.5f));
            paint.setColor(muted ? ADDON : sub);
            canvas.drawText(value(muted), getWidth() - pad, top, paint);

            float cy = getHeight() - px(compact ? 12 : 18);
            int s = px(compact ? 14 : 16);
            Drawable icon = muted ? speakerMuted : speaker;
            icon.setBounds((int) pad, (int) (cy - s / 2f), (int) pad + s, (int) (cy + s / 2f));
            icon.setTint(text);
            icon.draw(canvas);
            float left = pad + s + px(10), right = getWidth() - pad;
            float h = px(4);
            box.set(left, cy - h / 2, right, cy + h / 2);
            paint.setColor(light ? 0x1F000000 : 0x29FFFFFF);
            canvas.drawRoundRect(box, h, h, paint);
            box.right = left + (right - left) * (volumeFixed() ? 1f : level());
            paint.setColor(light ? 0xFF111114 : 0xFFFFFFFF);
            paint.setAlpha(muted || volumeFixed() ? 80 : 255);
            canvas.drawRoundRect(box, h, h, paint);
            paint.setAlpha(255);
        }
    }
}
