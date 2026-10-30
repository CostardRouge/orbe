package com.gathin.tvhome;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

/**
 * appearance: dark (the default), light or auto, for everything the launcher draws: Home, the Control Center and
 * Launcher settings. Auto is light from sunrise to sunset (the sun at config.xml's latitude and longitude, worked out
 * offline) or between appearance_light_at and appearance_dark_at. Launcher settings' choice wins over config.xml and
 * the theme; the Control Center's button goes round automatic, light and dark, and writes the same choice.
 *
 * Light is drawn by turning the whites Home's text and icons are drawn in into a dark ink ({@link #ink}), so the
 * layouts keep a single set of colours.
 */
final class Appearance {
    static final String DARK = "dark";
    static final String LIGHT = "light";
    static final String AUTO = "auto";
    static final String SCHEDULE = "schedule";
    /** Launcher settings' choice, in Config.SETTINGS_NAME. */
    static final String KEY = "appearance";
    /** Home settings' choice for auto: sun or schedule, over config.xml's and the theme's appearance_auto. */
    static final String AUTO_KEY = "appearance_auto";
    /** Text and icons in the light appearance. */
    static final int INK = 0xFF111114;

    private Appearance() {}

    /** dark, light or auto; anything else is dark. */
    static String mode(String value) {
        String v = value == null ? "" : value.trim();
        return LIGHT.equals(v) || AUTO.equals(v) ? v : DARK;
    }

    /** Light at this minute of the day? Auto is light from lightFrom (included) to darkFrom, across midnight too. */
    static boolean lightAt(String mode, int lightFrom, int darkFrom, int minute) {
        if (LIGHT.equals(mode)) return true;
        if (!AUTO.equals(mode)) return false;
        if (lightFrom == darkFrom) return false;
        return lightFrom < darkFrom ? minute >= lightFrom && minute < darkFrom : minute >= lightFrom || minute < darkFrom;
    }

    /** The Control Center's button: automatic, then light, then dark, and round again. */
    static String next(String mode) {
        return AUTO.equals(mode) ? LIGHT : LIGHT.equals(mode) ? DARK : AUTO;
    }

    /** "07:30" as minutes of the day, or the fallback when it is not a time. */
    static int minutes(String hhmm, int fallback) {
        try {
            LocalTime t = LocalTime.parse(hhmm.trim().length() == 4 ? "0" + hhmm.trim() : hhmm.trim());
            return t.getHour() * 60 + t.getMinute();
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    /** Today's {light from, dark from}: the sun's rise and set, or the schedule. */
    static int[] window(Context context, String auto, String lightAt, String darkAt) {
        if (SCHEDULE.equals(auto)) return new int[] {minutes(lightAt, 7 * 60), minutes(darkAt, 19 * 60 + 30)};
        return WallpaperMood.sun(LocalDate.now(), context.getString(R.string.latitude),
                context.getString(R.string.longitude), ZoneId.systemDefault());
    }

    /** The mode in force: Launcher settings' choice, else config.xml or the theme. */
    static String chosenMode(Context context, String configMode) {
        return mode(context.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE).getString(KEY, configMode));
    }

    /** Is the launcher light right now? */
    static boolean light(Context context, Config config) {
        return light(context, config.appearanceMode, config.appearanceAuto, config.appearanceLightAt, config.appearanceDarkAt);
    }

    static boolean light(Context context, String configMode, String auto, String lightAt, String darkAt) {
        String mode = chosenMode(context, configMode);
        if (!AUTO.equals(mode)) return LIGHT.equals(mode);
        int[] w = window(context, auto, lightAt, darkAt);
        LocalTime now = LocalTime.now();
        return lightAt(mode, w[0], w[1], now.getHour() * 60 + now.getMinute());
    }


    /** White (whatever its alpha) becomes the ink, with the same alpha; every other colour is kept. */
    static int inkFor(int color) {
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        if (r < 0xE0 || g < 0xE0 || b < 0xE0) return color;
        return (color & 0xFF000000) | (INK & 0x00FFFFFF);
    }

    private static final int[][] STATES = {
        {android.R.attr.state_focused}, {android.R.attr.state_selected}, {android.R.attr.state_activated},
        {android.R.attr.state_pressed}, {}
    };

    static ColorStateList ink(ColorStateList colors) {
        if (colors == null) return null;
        int[] out = new int[STATES.length];
        for (int i = 0; i < STATES.length; i++) out[i] = inkFor(colors.getColorForState(STATES[i], colors.getDefaultColor()));
        return new ColorStateList(STATES, out);
    }

    /** Turns the white text and icons under view into the ink; white shadows behind dark text become light ones. */
    static void ink(View view) {
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            text.setTextColor(ink(text.getTextColors()));
            if (text.getCompoundDrawableTintList() != null) text.setCompoundDrawableTintList(ink(text.getCompoundDrawableTintList()));
            if (text.getShadowRadius() > 0) {
                text.setShadowLayer(text.getShadowRadius(), text.getShadowDx(), text.getShadowDy(), 0x59FFFFFF);
            }
        } else if (view instanceof ImageView) {
            ImageView image = (ImageView) view;
            if (image.getImageTintList() != null) image.setImageTintList(ink(image.getImageTintList()));
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) ink(group.getChildAt(i));
        }
    }
}
