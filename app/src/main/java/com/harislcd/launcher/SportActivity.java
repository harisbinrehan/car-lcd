package com.harislcd.launcher;

import android.content.SharedPreferences;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

/**
 * 2.31 Sport: the speed, big. Or a timed run: with the car standing still the timer is ready; it starts as the car moves
 * off and stops at the speed chosen (60, 80 or 100 km/h), and the best time for each is kept. The speed is the GPS's
 * (from the engine when an OBD adapter reads it); between two GPS fixes the moments of moving off and of reaching the
 * speed are found by drawing a straight line between the fixes, so a unit with a fix a second is good to about a
 * quarter of a second. Opened from the Drive page.
 */
public class SportActivity extends AppCompatActivity implements LocationListener {

    private static final int[] TARGETS = {60, 80, 100};
    private static final float MOVE = 1.0f;          // km/h: above this the car has moved off
    private static final float STILL = 0.8f;         // km/h: below this (for a second) it stands still

    private enum State { WAIT_STOP, READY, RUNNING, DONE }

    private LocationManager lm;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private TextView speed, unit, big, line, best, gps, modeSpeed, modeTimer, rpm;
    private final TextView[] targetPills = new TextView[TARGETS.length];
    private LinearLayout timerSide, targetRow;
    private boolean timer;
    private int target;
    private State state = State.WAIT_STOP;

    // the last fix: time (s, elapsed realtime) and speed (km/h); and where it was, for a speed of our own when the fix has none
    private double lastT = -1, lastV;
    private Location lastLoc;
    private double stillSince = -1;
    private double startT, result;
    private int fixes;
    private double firstFixT = -1;
    private double shownV;
    private double clockShift;           // this phone's clock minus the fixes' clock (the emulator's fixes keep their own)

    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); ui.postDelayed(this, 50); }
    };

    private int dp(float v) { return Ui.dp(this, v); }

    private SharedPreferences prefs() { return getSharedPreferences("carlcd", MODE_PRIVATE); }

    @Override
    protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(Scale.wrap(base)); }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(ThemeStore.style(this, ThemeStore.theme(this)));
        ThemeStore.applyAccent(this);
        ThemeStore.applyNight(this);
        super.onCreate(savedInstanceState);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        timer = prefs().getBoolean("sport_timer", false);
        target = prefs().getInt("sport_target", 100);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.screen_bg);
        root.setPadding(dp(28), dp(16), dp(28), dp(16));
        LinearLayout head = Ui.header(this, "SPORT");
        modeSpeed = Ui.pill(this, "Speed", !timer);
        modeSpeed.setOnClickListener(v -> setTimer(false));
        head.addView(modeSpeed, Ui.pillParams(this, 10));
        modeTimer = Ui.pill(this, "Timer", timer);
        modeTimer.setOnClickListener(v -> setTimer(true));
        head.addView(modeTimer, Ui.pillParams(this, 10));
        root.addView(head);

        LinearLayout body = new LinearLayout(this);
        body.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(body, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // the speed
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER);
        speed = Ui.text(this, "0", 210, R.attr.cFg);
        speed.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        speed.setIncludeFontPadding(false);
        speed.setGravity(Gravity.CENTER);
        left.addView(speed);
        unit = Ui.text(this, "km/h", 28, R.attr.cMuted);
        unit.setLetterSpacing(0.12f);
        unit.setGravity(Gravity.CENTER);
        left.addView(unit);
        rpm = Ui.text(this, "", 22, R.attr.cAccent);
        rpm.setPadding(0, dp(10), 0, 0);
        rpm.setGravity(Gravity.CENTER);
        left.addView(rpm);
        body.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        // the timer
        timerSide = new LinearLayout(this);
        timerSide.setOrientation(LinearLayout.VERTICAL);
        timerSide.setGravity(Gravity.CENTER_VERTICAL);
        timerSide.setBackgroundResource(R.drawable.card_bg);
        timerSide.setPadding(dp(30), dp(24), dp(30), dp(24));
        targetRow = new LinearLayout(this);
        for (int i = 0; i < TARGETS.length; i++) {
            final int t = TARGETS[i];
            TextView p = Ui.pill(this, "0–" + t, t == target);
            p.setContentDescription("Time from 0 to " + t + " kilometres an hour");
            p.setOnClickListener(v -> setTarget(t));
            targetRow.addView(p, Ui.pillParams(this, i == 0 ? 0 : 10));
            targetPills[i] = p;
        }
        timerSide.addView(targetRow);
        big = Ui.text(this, "", 84, R.attr.cFg);
        big.setTypeface(big.getTypeface(), android.graphics.Typeface.BOLD);
        big.setPadding(0, dp(18), 0, 0);
        big.setSingleLine(true);
        timerSide.addView(big);
        line = Ui.text(this, "", 21, R.attr.cFg);
        line.setPadding(0, dp(4), 0, 0);
        timerSide.addView(line);
        best = Ui.text(this, "", 18, R.attr.cMuted);
        best.setPadding(0, dp(16), 0, 0);
        timerSide.addView(best);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(dp(540), LinearLayout.LayoutParams.WRAP_CONTENT);
        body.addView(timerSide, tl);

        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        TextView safe = Ui.text(this, "Time runs on a track or a closed road only. Let a passenger watch the screen.", 16, R.attr.cMuted);
        foot.addView(safe, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        gps = Ui.text(this, "", 16, R.attr.cMuted);
        foot.addView(gps);
        root.addView(foot);
        setContentView(root);
        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        showMode();
        (timer ? modeTimer : modeSpeed).requestFocus();
    }

    private void setTimer(boolean on) {
        if (timer == on) return;
        timer = on;
        prefs().edit().putBoolean("sport_timer", on).apply();
        Diag.log("sport", on ? "timer" : "speed");
        restyle(modeSpeed, !on);
        restyle(modeTimer, on);
        state = lastV < STILL ? State.READY : State.WAIT_STOP;
        showMode();
    }

    private void setTarget(int t) {
        target = t;
        prefs().edit().putInt("sport_target", t).apply();
        for (int i = 0; i < TARGETS.length; i++) restyle(targetPills[i], TARGETS[i] == t);
        if (state == State.DONE || state == State.RUNNING) state = lastV < STILL ? State.READY : State.WAIT_STOP;
        refresh();
    }

    private void restyle(TextView p, boolean on) {
        int fg = ThemeStore.color(this, R.attr.cFg), card = ThemeStore.color(this, R.attr.cCard), hair = ThemeStore.color(this, R.attr.cHair);
        int accent = ThemeStore.color(this, R.attr.cAccent), onAccent = ThemeStore.color(this, R.attr.cOnAccent);
        p.setTextColor(on ? onAccent : fg);
        p.setBackground(Ui.focusable(this, on ? accent : card, 28, 1, on ? accent : hair));
    }

    private void showMode() {
        timerSide.setVisibility(timer ? View.VISIBLE : View.GONE);
        speed.setTextSize(timer ? 170 : 240);
        refresh();
    }

    // ---------- GPS ----------

    @Override
    public void onLocationChanged(@NonNull Location l) {
        double t = l.getElapsedRealtimeNanos() / 1e9;
        double v;
        if (l.hasSpeed()) v = l.getSpeed() * 3.6;
        else if (lastLoc != null && t > lastT) v = l.distanceTo(lastLoc) / (t - lastT) * 3.6;     // the position is used here only
        else v = 0;
        double obd = obdSpeed();
        if (!Double.isNaN(obd)) v = obd;
        fixes++;
        if (firstFixT < 0) firstFixT = t;
        clockShift = SystemClock.elapsedRealtimeNanos() / 1e9 - t;
        step(t, v);
        lastLoc = l;
    }

    /** The engine's own speed when an OBD adapter reads it, else NaN. */
    private static double obdSpeed() {
        try { return Obd.value("speed"); } catch (Throwable e) { return Double.NaN; }
    }

    /** One speed reading (time in s, speed in km/h): moves the timer along. */
    private void step(double t, double v) {
        double pt = lastT, pv = lastV;
        lastT = t;
        lastV = v;
        if (v < STILL) { if (stillSince < 0) stillSince = t; } else stillSince = -1;
        if (!timer) return;
        switch (state) {
            case WAIT_STOP:
            case DONE:
                if (stillSince >= 0 && t - stillSince >= 1.0) { state = State.READY; Diag.log("sport", "ready for 0-" + target); }
                break;
            case READY:
                if (v >= MOVE) {
                    // it moved off between the last fix and this one: where the line between them crossed MOVE
                    startT = pt >= 0 && v > pv ? pt + (t - pt) * (MOVE - pv) / (v - pv) : t;
                    state = State.RUNNING;
                    Diag.log("sport", "run started");
                }
                break;
            case RUNNING:
                if (v >= target) {
                    double end = pt >= 0 && v > pv ? pt + (t - pt) * (target - pv) / (v - pv) : t;
                    result = Math.max(0.1, end - startT);
                    state = State.DONE;
                    stillSince = -1;
                    String key = "sport_best_" + target;
                    float old = prefs().getFloat(key, 0f);
                    newBest = old <= 0 || result < old;
                    if (newBest) prefs().edit().putFloat(key, (float) result).apply();
                    Diag.log("sport", String.format(Locale.US, "0-%d in %.2f s%s", target, result, newBest ? " (best)" : ""));
                } else if (v < STILL || t - startT > 60) {
                    state = State.READY;          // stopped again, or took a minute: not a run
                    Diag.log("sport", "run given up");
                }
                break;
        }
    }

    private boolean newBest;

    // ---------- the screen ----------

    private void refresh() {
        double v = lastT < 0 ? 0 : lastV;
        double obd = obdSpeed();
        if (!Double.isNaN(obd)) v = obd;
        double now = SystemClock.elapsedRealtimeNanos() / 1e9 - clockShift;      // on the fixes' clock
        if (lastT >= 0 && now - lastT > 5 && Double.isNaN(obd)) v = 0;   // no fix for 5 s
        shownV += (v - shownV) * 0.35;
        if (Math.abs(v - shownV) < 0.3) shownV = v;
        String s = String.valueOf(Math.round(shownV));
        if (!s.contentEquals(speed.getText())) speed.setText(s);
        double r = Double.NaN;
        try { if (Obd.reads("rpm")) r = Obd.value("rpm"); } catch (Throwable ignored) {}
        String rs = Double.isNaN(r) ? "" : Math.round(r) + " rpm";
        if (!rs.contentEquals(rpm.getText())) rpm.setText(rs);
        rpm.setVisibility(rs.isEmpty() ? View.GONE : View.VISIBLE);

        if (lastT < 0) gps.setText("Waiting for GPS");
        else if (now - lastT > 5) gps.setText("No GPS fix");
        else if (fixes > 3) {
            long n = Math.max(1, Math.round((fixes - 1) / Math.max(0.5, lastT - firstFixT)));
            gps.setText("GPS: " + n + (n == 1 ? " update" : " updates") + " a second");
        }
        else gps.setText("GPS ready");
        if (!timer) return;

        int accent = ThemeStore.color(this, R.attr.cAccent), fg = ThemeStore.color(this, R.attr.cFg);
        switch (state) {
            case WAIT_STOP:
                big.setText("—");
                big.setTextColor(fg);
                line.setText("Stop the car to get the timer ready");
                break;
            case READY:
                big.setText("0.00 s");
                big.setTextColor(accent);
                line.setText("Ready. It starts as you move off and stops at " + target + " km/h");
                break;
            case RUNNING:
                big.setText(String.format(Locale.US, "%.2f s", Math.max(0, now - startT)));
                big.setTextColor(fg);
                line.setText("Going for " + target + " km/h");
                break;
            case DONE:
                big.setText(String.format(Locale.US, "%.2f s", result));
                big.setTextColor(accent);
                line.setText("0–" + target + " km/h" + (newBest ? ", your best" : "") + ". Stop for another run");
                break;
        }
        StringBuilder b = new StringBuilder("Best:  ");
        for (int i = 0; i < TARGETS.length; i++) {
            float x = prefs().getFloat("sport_best_" + TARGETS[i], 0f);
            if (i > 0) b.append("   ·   ");
            b.append("0–").append(TARGETS[i]).append("  ").append(x > 0 ? String.format(Locale.US, "%.2f s", x) : "—");
        }
        best.setText(b);
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            if (lm != null && lm.isProviderEnabled(LocationManager.GPS_PROVIDER))
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0, 0f, this);   // every fix the receiver gives
        } catch (SecurityException e) { gps.setText("No location permission"); }
        ui.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(tick);
        if (lm != null) try { lm.removeUpdates(this); } catch (SecurityException ignored) {}
    }

    @Override public void onProviderEnabled(@NonNull String provider) {}
    @Override public void onProviderDisabled(@NonNull String provider) {}
    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
}
