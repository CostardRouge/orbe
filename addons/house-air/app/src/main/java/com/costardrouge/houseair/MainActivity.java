package com.costardrouge.houseair;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONException;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The house, each room and the outside, one line each, then Look again and Settings. */
public final class MainActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView status;
    private LinearLayout measures;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = page(this);
        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextSize(28);
        title.setTextColor(0xFFFFFFFF);
        page.addView(title);
        status = new TextView(this);
        status.setTextSize(15);
        status.setTextColor(0xFF8B949E);
        status.setPadding(0, 0, 0, dp(12));
        page.addView(status);
        measures = new LinearLayout(this);
        measures.setOrientation(LinearLayout.VERTICAL);
        page.addView(measures);
        Row again = new Row(this, getString(R.string.look_again), getString(R.string.look_again_detail), () -> load(true));
        page.addView(again);
        page.addView(new Row(this, getString(R.string.settings), getString(R.string.settings_detail),
                () -> startActivity(new Intent(this, SettingsActivity.class))));
        again.requestFocus();
    }

    /** A dark page with TV margins, scrolling when there are many rooms. */
    static LinearLayout page(Activity activity) {
        float density = activity.getResources().getDisplayMetrics().density;
        LinearLayout page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(Math.round(48 * density), Math.round(32 * density), Math.round(48 * density), Math.round(32 * density));
        ScrollView scroll = new ScrollView(activity);
        scroll.setBackgroundColor(0xFF0D1117);
        scroll.setFocusable(false);   // the first row or field takes the focus, not the page
        scroll.addView(page);
        activity.setContentView(scroll);
        return page;
    }

    @Override
    protected void onResume() {
        super.onResume();
        load(false);
    }

    @Override
    protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }

    private void load(boolean now) {
        status.setText(R.string.reading);
        worker.execute(() -> {
            Feed.Result result = Feed.get(this, now);
            runOnUiThread(() -> show(result));
        });
    }

    private void show(Feed.Result result) {
        if (isDestroyed()) return;
        measures.removeAllViews();
        Reading reading = null;
        try {
            if (result.json != null) reading = Reading.parse(result.json);
        } catch (JSONException e) {
            // Only messages that parse are kept.
        }
        status.setText(statusLine(result.problem, reading));
        if (reading == null) return;
        long now = System.currentTimeMillis() / 1000;
        measure(getString(R.string.house), getString(R.string.house_detail), reading.house);
        for (Reading.Air room : reading.rooms) {
            boolean silent = room.empty() || room.at > 0 && !Reading.fresh(room.at, now);
            measure(room.name, silent ? getString(R.string.silent) : null, silent ? null : room);
        }
        measure(getString(R.string.outside), null, reading.outside);
    }

    private String statusLine(int problem, Reading reading) {
        if (new Store(this).demo()) return getString(R.string.demo_on);
        switch (problem) {
            case Feed.NOT_SET: return getString(R.string.not_set);
            case Feed.REFUSED: return getString(R.string.error_refused);
            case Feed.NOT_ALLOWED: return getString(R.string.error_not_allowed, Store.TOPIC);
            case Feed.TLS: return getString(R.string.error_tls);
            case Feed.UNREACHABLE: return getString(R.string.error_unreachable);
            case Feed.NOTHING: return getString(R.string.error_nothing, Store.TOPIC);
            case Feed.PAYLOAD: return getString(R.string.error_payload, Store.TOPIC);
            default: break;
        }
        if (reading == null) return "";
        String time = DateFormat.getTimeFormat(this).format(new Date(reading.at * 1000));
        return getString(Reading.fresh(reading.at, System.currentTimeMillis() / 1000)
                ? R.string.measured_at : R.string.stale, time);
    }

    private void measure(String name, String detail, Reading.Air air) {
        Row row = new Row(this, name, detail, null);
        row.setValue(air == null ? "–" : line(air));
        measures.addView(row);
    }

    /** "21,8° · 47 % · 820 ppm · 6 µg/m³", only with what was measured. */
    static String line(Reading.Air air) {
        List<String> parts = new ArrayList<>();
        Locale locale = Locale.getDefault();
        if (!Double.isNaN(air.t)) parts.add(String.format(locale, "%.1f°", air.t));
        if (!Double.isNaN(air.rh)) parts.add(String.format(locale, "%.0f\u00A0%%", air.rh));
        if (!Double.isNaN(air.co2)) parts.add(String.format(locale, "%.0f\u00A0ppm", air.co2));
        if (!Double.isNaN(air.pm25)) parts.add(String.format(locale, "%.0f\u00A0µg/m³", air.pm25));
        return parts.isEmpty() ? "–" : String.join("  ·  ", parts);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
