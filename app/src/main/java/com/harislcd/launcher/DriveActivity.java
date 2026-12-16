package com.harislcd.launcher;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * The trip computer (distance, drive time, average and top speed since the trip started) and where the car was
 * last parked. Opened by a tap on the speed on the home screen. The numbers come from the home screen's GPS
 * listener (see Trip) and refresh every second while this page is open.
 */
public class DriveActivity extends AppCompatActivity {

    private TextView dist, time, avg, top, since, parked;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); ui.postDelayed(this, 1000); }
    };

    private int dp(float v) { return Ui.dp(this, v); }

    @Override
    protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(Scale.wrap(base)); }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(ThemeStore.style(this, ThemeStore.theme(this)));
        ThemeStore.applyNight(this);
        super.onCreate(savedInstanceState);
        Trip.load(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.screen_bg);
        root.setPadding(dp(28), dp(16), dp(28), dp(24));
        LinearLayout head = Ui.header(this, "DRIVE");
        TextView reset = Ui.pill(this, "Start a new trip", false);
        reset.setOnClickListener(v -> { Trip.reset(this); refresh(); Toast.makeText(this, "New trip started", Toast.LENGTH_SHORT).show(); });
        head.addView(reset, Ui.pillParams(this, 10));
        root.addView(head);

        LinearLayout grid = new LinearLayout(this);
        grid.setPadding(0, dp(16), 0, 0);
        dist = stat(grid, "Distance", true);
        time = stat(grid, "Driving time", false);
        avg = stat(grid, "Average speed", false);
        top = stat(grid, "Top speed", false);
        root.addView(grid, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(200)));
        since = Ui.text(this, "", 16, R.attr.cMuted);
        since.setPadding(dp(6), dp(12), 0, 0);
        root.addView(since);

        LinearLayout park = new LinearLayout(this);
        park.setGravity(Gravity.CENTER_VERTICAL);
        park.setBackgroundResource(R.drawable.card_bg);
        park.setPadding(dp(26), dp(18), dp(18), dp(18));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView pl = Ui.text(this, "LAST PARKED", 13, R.attr.cMuted);
        pl.setLetterSpacing(0.16f);
        words.addView(pl);
        parked = Ui.text(this, "", 24, R.attr.cFg);
        parked.setPadding(0, dp(6), 0, 0);
        words.addView(parked);
        park.addView(words, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView map = Ui.pill(this, "Show on the map", true);
        map.setOnClickListener(v -> openMap());
        park.addView(map, Ui.pillParams(this, 10));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        plp.setMargins(0, dp(20), 0, 0);
        root.addView(park, plp);
        setContentView(root);
        reset.requestFocus();
    }

    private TextView stat(LinearLayout grid, String name, boolean first) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackgroundResource(R.drawable.card_bg);
        c.setPadding(dp(26), 0, dp(16), 0);
        TextView l = Ui.text(this, name.toUpperCase(Locale.US), 13, R.attr.cMuted);
        l.setLetterSpacing(0.16f);
        c.addView(l);
        TextView v = Ui.text(this, "–", 52, R.attr.cFg);
        v.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        v.setPadding(0, dp(8), 0, 0);
        v.setSingleLine(true);
        c.addView(v);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        lp.setMargins(first ? 0 : dp(14), 0, 0, 0);
        grid.addView(c, lp);
        return v;
    }

    private void refresh() {
        double km = Trip.metres / 1000.0;
        dist.setText(km < 10 ? String.format(Locale.US, "%.1f km", km) : String.format(Locale.US, "%d km", Math.round(km)));
        long m = Trip.driveMs / 60000;
        time.setText(m < 60 ? m + " min" : (m / 60) + " h " + (m % 60) + " min");
        double a = Trip.avgKmh();
        avg.setText(a <= 0 ? "–" : Math.round(a) + " km/h");
        top.setText(Trip.topKmh <= 0 ? "–" : Math.round(Trip.topKmh) + " km/h");
        since.setText(Trip.startedAt == 0 ? "The trip starts when the car moves. It starts again by itself after the car has stood for four hours."
                : "Since " + new SimpleDateFormat("EEEE h:mm a", Locale.US).format(new Date(Trip.startedAt))
                + ". It starts again by itself after the car has stood for four hours.");
        long at = Trip.parkedAt(this);
        parked.setText(at == 0 ? "Not yet: kept each time the car comes to a stop"
                : new SimpleDateFormat("EEEE, MMMM d, h:mm a", Locale.US).format(new Date(at)) + "  ·  " + ago(at));
    }

    private static String ago(long at) {
        long min = (System.currentTimeMillis() - at) / 60000;
        if (min < 1) return "just now";
        if (min < 60) return min + " min ago";
        long h = min / 60;
        return h < 48 ? h + " h ago" : (h / 24) + " days ago";
    }

    private void openMap() {
        double[] p = Trip.parkedPlace(this);
        if (p == null) { Toast.makeText(this, "No parked spot kept yet", Toast.LENGTH_SHORT).show(); return; }
        Uri u = Uri.parse(String.format(Locale.US, "geo:%.6f,%.6f?q=%.6f,%.6f(Parked)", p[0], p[1], p[0], p[1]));
        try { startActivity(new Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Diag.log("drive", "parked spot on the map"); }
        catch (Exception e) { Toast.makeText(this, "No map app on this unit", Toast.LENGTH_SHORT).show(); }
    }

    @Override protected void onResume() { super.onResume(); ui.post(tick); }

    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(tick); Trip.save(this); }
}
