package com.gathin.tvhome;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/**
 * The house's and the outside's temperature in the line header (house_air_provider), as plain text: nothing to focus.
 * A companion app signed with this launcher's key reads the sensors; the launcher only asks it, over the provider,
 * while Home is on screen. A reading that is missing or over half an hour old shows nothing at all.
 */
final class HouseAir extends LinearLayout {
    private static final long EVERY_MS = 60_000, FRESH_S = 30 * 60;
    /** The usual limit for a room that needs airing. */
    static final int CO2_HIGH = 1000;
    private static final int AMBER = 0xFFFFB74D, AMBER_ON_LIGHT = 0xFF9A5B00;

    private final Uri provider;
    private final TextView house, co2, outside;
    private final TextView like;
    private final boolean light;
    private final Runnable ask = this::ask;
    private boolean running, asking;

    /** like: the header text whose colour this one follows. */
    HouseAir(Context context, String authority, TextView like, boolean light) {
        super(context);
        this.provider = Uri.parse("content://" + authority);
        this.like = like;
        this.light = light;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        house = text(0);
        co2 = text(8);
        outside = text(18);
        setVisibility(GONE);
    }

    private TextView text(int marginDp) {
        float density = getResources().getDisplayMetrics().density;
        TextView view = new TextView(getContext());
        view.setTypeface(like.getTypeface());
        view.setTextSize(13.5f);
        view.setSingleLine(true);
        view.setIncludeFontPadding(false);
        view.setCompoundDrawablePadding(Math.round(5 * density));
        LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Math.round(marginDp * density);
        addView(view, lp);
        return view;
    }

    void start() {
        running = true;
        removeCallbacks(ask);
        ask();
    }

    void stop() {
        running = false;
        removeCallbacks(ask);
    }

    /** One question at a time, off the main thread: the companion may have to reach the network to answer. */
    private void ask() {
        if (!running) return;
        postDelayed(ask, EVERY_MS);
        if (asking) return;
        asking = true;
        Context app = getContext().getApplicationContext();
        new Thread(() -> {
            String json = read(app, provider);
            post(() -> {
                asking = false;
                show(json);
            });
        }, "house-air").start();
    }

    private static String read(Context context, Uri provider) {
        try {
            PackageManager pm = context.getPackageManager();
            ProviderInfo info = pm.resolveContentProvider(provider.getAuthority(), 0);
            // Not installed, or another app under this name: the header stays as it is.
            if (info == null || pm.checkSignatures(context.getPackageName(), info.packageName)
                    != PackageManager.SIGNATURE_MATCH) return null;
            Bundle answer = context.getContentResolver().call(provider, "read", null, null);
            return answer == null ? null : answer.getString("json");
        } catch (RuntimeException e) {
            return null;   // the companion was updated or crashed while answering; the next minute asks again
        }
    }

    private void show(String json) {
        double in = Double.NaN, ppm = Double.NaN, out = Double.NaN;
        String sky = "";
        try {
            JSONObject o = new JSONObject(json == null ? "{}" : json);
            if (fresh(o.optLong("maj", 0), System.currentTimeMillis() / 1000)) {
                in = measure(o.optJSONObject("maison"), "t", -60, 70);
                ppm = measure(o.optJSONObject("maison"), "co2", 200, 20000);
                JSONObject weather = o.optJSONObject("dehors");
                out = measure(weather, "t", -60, 70);
                if (weather != null) sky = weather.optString("etat", "");
            }
        } catch (JSONException e) {
            // Not a reading: nothing to show.
        }
        int color = like.getCurrentTextColor();
        Locale locale = Locale.getDefault();
        put(house, Double.isNaN(in) ? "" : String.format(locale, "%.1f°", in), color, CcIcon.HOME);
        put(co2, Double.isNaN(ppm) ? "" : String.format(locale, "%.0f\u00A0ppm", ppm),
                ppm >= CO2_HIGH ? light ? AMBER_ON_LIGHT : AMBER : color, null);
        put(outside, Double.isNaN(out) ? "" : whole(out), color, icon(sky));
        boolean any = house.getVisibility() == VISIBLE || co2.getVisibility() == VISIBLE
                || outside.getVisibility() == VISIBLE;
        setVisibility(any ? VISIBLE : GONE);
    }

    private void put(TextView view, String text, int color, String path) {
        view.setText(text);
        view.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
        view.setTextColor(color);
        Drawable icon = path == null ? null : CcIcon.of(path);
        if (icon != null) {
            int size = Math.round(15 * getResources().getDisplayMetrics().density);
            icon.setBounds(0, 0, size, size);
            icon.setTint(color);
        }
        view.setCompoundDrawables(icon, null, null, null);
    }

    private static double measure(JSONObject o, String key, double min, double max) {
        double d = o == null || o.isNull(key) ? Double.NaN : o.optDouble(key, Double.NaN);
        return d >= min && d <= max ? d : Double.NaN;
    }

    /** The outside in whole degrees, never "-0°". */
    static String whole(double degrees) {
        return Math.round(degrees) + "°";
    }

    /** Up to half an hour old, or a few minutes ahead of a TV clock that runs behind. */
    static boolean fresh(long at, long nowS) {
        return at > nowS - FRESH_S && at < nowS + 5 * 60;
    }

    /** Home Assistant's weather words, down to the few skies worth telling apart at this size. */
    static String icon(String sky) {
        switch (sky) {
            case "sunny":
                return CcIcon.SUN;
            case "clear-night":
                return CcIcon.MOON;
            case "rainy":
            case "pouring":
            case "lightning-rainy":
                return CcIcon.RAIN;
            case "snowy":
            case "snowy-rainy":
            case "hail":
                return CcIcon.SNOW;
            default:
                return CcIcon.CLOUD;
        }
    }
}
