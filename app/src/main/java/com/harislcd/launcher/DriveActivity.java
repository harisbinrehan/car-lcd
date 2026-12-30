package com.harislcd.launcher;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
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
        ThemeStore.applyAccent(this);
        ThemeStore.applyNight(this);
        super.onCreate(savedInstanceState);
        Trip.load(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.screen_bg);
        root.setPadding(dp(28), dp(16), dp(28), 0);
        LinearLayout head = Ui.header(this, "DRIVE");
        TextView reset = Ui.pill(this, "Start a new trip", false);
        reset.setOnClickListener(v -> { Trip.reset(this); refresh(); buildTrips(); Toast.makeText(this, "New trip started", Toast.LENGTH_SHORT).show(); });
        head.addView(reset, Ui.pillParams(this, 10));
        // 2.31: the big speed and the 0-100 timer
        TextView sport = Ui.pill(this, "Sport", false);
        sport.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_speed, 0, 0, 0);
        sport.setCompoundDrawablePadding(dp(8));
        sport.setOnClickListener(v -> startActivity(new Intent(this, SportActivity.class)));
        head.addView(sport, Ui.pillParams(this, 10));
        // 2.31: the engine's own readings and fault codes through an OBD adapter
        TextView engine = Ui.pill(this, "Engine", false);
        engine.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_engine, 0, 0, 0);
        engine.setCompoundDrawablePadding(dp(8));
        engine.setOnClickListener(v -> startActivity(new Intent(this, EngineActivity.class)));
        head.addView(engine, Ui.pillParams(this, 10));
        root.addView(head);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, 0, 0, dp(24));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout outer = root;
        root = body;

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
        TextView map = Ui.pill(this, "Show on the map", false);
        map.setOnClickListener(v -> openMap());
        park.addView(map, Ui.pillParams(this, 10));
        TextView walk = Ui.pill(this, "Walk to it", true);
        walk.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_nav, 0, 0, 0);
        walk.setCompoundDrawablePadding(dp(8));
        walk.setOnClickListener(v -> { double[] p = Trip.parkedPlace(this); if (p == null) Toast.makeText(this, "No parked spot kept yet", Toast.LENGTH_SHORT).show(); else navigate(p, "Parked car", true); });
        park.addView(walk, Ui.pillParams(this, 10));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        plp.setMargins(0, dp(20), 0, 0);
        root.addView(park, plp);

        // 2.29: fuel, places, recent trips
        LinearLayout row2 = new LinearLayout(this);
        LinearLayout.LayoutParams r2 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        r2.setMargins(0, dp(20), 0, 0);
        root.addView(row2, r2);
        fuelCard = card(row2, "Fuel", true);
        placesCard = card(row2, "Places", false);
        tripsCard = card(root, "Recent trips", true);
        ((LinearLayout.LayoutParams) tripsCard.getLayoutParams()).setMargins(0, dp(20), 0, 0);
        buildFuel();
        buildPlaces();
        buildTrips();
        setContentView(outer);
        reset.requestFocus();
    }

    // ---------- 2.29: fuel, places (Home / Work), recent trips ----------

    private LinearLayout fuelCard, placesCard, tripsCard;
    private TextView fuelLine;

    private android.content.SharedPreferences prefs() { return getSharedPreferences("carlcd", MODE_PRIVATE); }

    private LinearLayout card(LinearLayout parent, String title, boolean first) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.card_bg);
        c.setPadding(dp(26), dp(18), dp(22), dp(18));
        LinearLayout.LayoutParams lp = parent.getOrientation() == LinearLayout.HORIZONTAL
                ? new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                : new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        if (!first) lp.setMargins(dp(14), 0, 0, 0);
        parent.addView(c, lp);
        c.setTag(title);
        return c;
    }

    private TextView label(LinearLayout c, String s) {
        TextView t = Ui.text(this, s.toUpperCase(Locale.US), 13, R.attr.cMuted);
        t.setLetterSpacing(0.16f);
        c.addView(t);
        return t;
    }

    /** km per litre and the price per litre (the owner sets them), and what this trip used. */
    private void buildFuel() {
        fuelCard.removeAllViews();
        label(fuelCard, "Fuel");
        fuelLine = Ui.text(this, "", 24, R.attr.cFg);
        fuelLine.setPadding(0, dp(6), 0, dp(4));
        fuelCard.addView(fuelLine);
        float kml = prefs().getFloat("fuel_kml", 22f);
        int price = prefs().getInt("fuel_price", 0);
        fuelCard.addView(stepper("Car does", String.format(Locale.US, "%.0f km/l", kml), "kml",
                d -> prefs().edit().putFloat("fuel_kml", Math.max(5f, Math.min(60f, kml + d))).apply()));
        fuelCard.addView(stepper("Fuel price", price == 0 ? "Not set" : "Rs " + price + " / l", "price",
                d -> prefs().edit().putInt("fuel_price", price == 0 && d > 0 ? 250 : Math.max(0, Math.min(2000, price + d * 5))).apply()));
        refreshFuel();
    }

    private void refreshFuel() {
        if (fuelLine == null) return;
        float kml = prefs().getFloat("fuel_kml", 22f);
        int price = prefs().getInt("fuel_price", 0);
        double litres = Trip.metres / 1000.0 / kml;
        fuelLine.setText(String.format(Locale.US, "This trip: %.1f l", litres) + (price > 0 ? "  ·  Rs " + Math.round(litres * price) : ""));
    }

    private interface Step { void by(int d); }

    private View stepper(String name, String value, String tag, Step step) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(8), 0, 0);
        r.addView(Ui.text(this, name, 17, R.attr.cMuted), new LinearLayout.LayoutParams(dp(110), LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView minus = Ui.pill(this, "−", false), plus = Ui.pill(this, "+", false);
        minus.setTag(tag + "-");
        plus.setTag(tag + "+");
        minus.setOnClickListener(v -> { step.by(-1); buildFuel(); refocus(tag + "-"); });
        plus.setOnClickListener(v -> { step.by(1); buildFuel(); refocus(tag + "+"); });
        r.addView(minus, new LinearLayout.LayoutParams(dp(60), dp(52)));
        TextView v = Ui.text(this, value, 19, R.attr.cFg);
        v.setGravity(Gravity.CENTER);
        r.addView(v, new LinearLayout.LayoutParams(dp(130), LinearLayout.LayoutParams.WRAP_CONTENT));
        r.addView(plus, new LinearLayout.LayoutParams(dp(60), dp(52)));
        return r;
    }

    private void refocus(String tag) {
        View v = getWindow().getDecorView().findViewWithTag(tag);
        if (v != null) v.requestFocus();
    }

    /** Home and Work: navigate there with one tap; "Set to here" keeps where the car is now (only on the unit). */
    private void buildPlaces() {
        placesCard.removeAllViews();
        label(placesCard, "Places");
        for (String key : new String[]{"home", "work"}) {
            String name = key.equals("home") ? "Home" : "Work";
            boolean set = prefs().contains("place_" + key + "_lat");
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, dp(10), 0, 0);
            LinearLayout w = new LinearLayout(this);
            w.setOrientation(LinearLayout.VERTICAL);
            w.addView(Ui.text(this, name, 21, R.attr.cFg));
            w.addView(Ui.text(this, set ? "Kept on this unit" : "Not set yet", 14, R.attr.cMuted));
            r.addView(w, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView here = Ui.pill(this, set ? "Move to here" : "Set to here", false);
            here.setTag("here_" + key);
            here.setOnClickListener(v -> {
                double[] p = Trip.here;
                if (p == null) { Toast.makeText(this, "Waiting for GPS: try again in a moment", Toast.LENGTH_SHORT).show(); return; }
                prefs().edit().putFloat("place_" + key + "_lat", (float) p[0]).putFloat("place_" + key + "_lon", (float) p[1]).apply();
                Diag.log("drive", name + " set");                          // the place itself is never written to the log
                Toast.makeText(this, name + " is where the car is now", Toast.LENGTH_SHORT).show();
                buildPlaces();
                refocus("go_" + key);
            });
            r.addView(here, Ui.pillParams(this, 8));
            TextView go = Ui.pill(this, "Go", set);
            go.setTag("go_" + key);
            go.setEnabled(set);
            go.setAlpha(set ? 1f : 0.5f);
            go.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_nav, 0, 0, 0);
            go.setCompoundDrawablePadding(dp(8));
            go.setOnClickListener(v -> navigate(new double[]{prefs().getFloat("place_" + key + "_lat", 0f),
                    prefs().getFloat("place_" + key + "_lon", 0f)}, name, false));
            r.addView(go, Ui.pillParams(this, 8));
            placesCard.addView(r);
        }
    }

    private void buildTrips() {
        tripsCard.removeAllViews();
        label(tripsCard, "Recent trips");
        java.util.List<long[]> h = Trip.history(this);
        if (h.isEmpty()) {
            TextView t = Ui.text(this, "A trip is kept here when it ends: with Start a new trip, or when the car moves off after "
                    + "standing four hours.", 16, R.attr.cMuted);
            t.setPadding(0, dp(8), 0, 0);
            tripsCard.addView(t);
            return;
        }
        float kml = prefs().getFloat("fuel_kml", 22f);
        int price = prefs().getInt("fuel_price", 0);
        SimpleDateFormat f = new SimpleDateFormat("EEE d MMM, h:mm a", Locale.US);
        for (long[] t : h) {
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, dp(10), 0, 0);
            r.addView(Ui.text(this, f.format(new Date(t[0])), 18, R.attr.cFg), new LinearLayout.LayoutParams(dp(260), LinearLayout.LayoutParams.WRAP_CONTENT));
            double km = t[2] / 1000.0;
            long min = t[3] / 60000;
            double avg = t[3] < 30_000 ? 0 : km / (t[3] / 3600_000.0);
            String fuel = String.format(Locale.US, "%.1f l", km / kml) + (price > 0 ? " · Rs " + Math.round(km / kml * price) : "");
            String[] cells = {km < 10 ? String.format(Locale.US, "%.1f km", km) : Math.round(km) + " km",
                    min < 60 ? min + " min" : (min / 60) + " h " + (min % 60) + " min",
                    avg <= 0 ? "–" : "avg " + Math.round(avg) + " km/h", "top " + t[4] + " km/h", fuel};
            for (String cell : cells) r.addView(Ui.text(this, cell, 18, R.attr.cMuted), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            tripsCard.addView(r);
        }
    }

    /** Turn-by-turn in Google Maps where it is installed, else any map app at that spot. */
    private void navigate(double[] p, String name, boolean walk) { navigate(this, p, name, walk); }

    static void navigate(android.content.Context c, double[] p, String name, boolean walk) {
        Uri nav = Uri.parse(String.format(Locale.US, "google.navigation:q=%.6f,%.6f%s", p[0], p[1], walk ? "&mode=w" : ""));
        Diag.log("drive", "navigate to " + name);
        try { c.startActivity(new Intent(Intent.ACTION_VIEW, nav).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; }
        catch (Exception ignored) {}
        Uri geo = Uri.parse(String.format(Locale.US, "geo:%.6f,%.6f?q=%.6f,%.6f(%s)", p[0], p[1], p[0], p[1], Uri.encode(name)));
        try { c.startActivity(new Intent(Intent.ACTION_VIEW, geo).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception e) { Toast.makeText(c, "No map app on this unit", Toast.LENGTH_SHORT).show(); }
    }

    /** 2.31: navigation to Home or Work (key "home" / "work") from the home screen; false if that place is not set. */
    static boolean navigateToPlace(android.content.Context c, String key, String name) {
        android.content.SharedPreferences p = c.getSharedPreferences("carlcd", MODE_PRIVATE);
        if (!p.contains("place_" + key + "_lat")) return false;
        navigate(c, new double[]{p.getFloat("place_" + key + "_lat", 0f), p.getFloat("place_" + key + "_lon", 0f)}, name, false);
        return true;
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
        refreshFuel();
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
