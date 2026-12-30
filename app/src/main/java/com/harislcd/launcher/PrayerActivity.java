package com.harislcd.launcher;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 2.29: today's prayer times (the next one large with how long until it), the Hijri date, the Qibla, and the choices
 * (calculation method, Asr, the reminder and its sound, the Hijri day). Opened from the chip on the home screen and
 * from Car LCD settings. All worked out on the unit from the last position (Prayer.place).
 */
public class PrayerActivity extends AppCompatActivity {

    private LinearLayout page;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() { build(); ui.postDelayed(this, 30_000); }
    };
    private SharedPreferences prefs;

    private int dp(float v) { return Ui.dp(this, v); }

    @Override
    protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(Scale.wrap(base)); }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(ThemeStore.style(this, ThemeStore.theme(this)));
        ThemeStore.applyAccent(this);
        ThemeStore.applyNight(this);
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("carlcd", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.screen_bg);
        root.setPadding(dp(28), dp(16), dp(28), 0);
        root.addView(Ui.header(this, "PRAYER TIMES"));
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, dp(4), 0, dp(24));
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    @Override protected void onResume() { super.onResume(); ui.post(tick); }

    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(tick); }

    private void build() {
        View had = getCurrentFocus();
        Object focusTag = had != null ? had.getTag() : null;
        page.removeAllViews();
        double[] at = Prayer.place(this);
        long now = System.currentTimeMillis();
        long[] t = Prayer.times(this, at[0], at[1], now);
        long[] next = Prayer.next(this, at[0], at[1], now);
        int cur = Prayer.current(this, at[0], at[1], now, 20 * 60_000L);
        int fg = ThemeStore.color(this, R.attr.cFg), accent = ThemeStore.color(this, R.attr.cAccent);
        int onAccent = ThemeStore.color(this, R.attr.cOnAccent);

        LinearLayout cols = new LinearLayout(this);
        LinearLayout left = column(), right = column();
        cols.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        rp.setMargins(dp(18), 0, 0, 0);
        cols.addView(right, rp);
        page.addView(cols);

        // ---- the next prayer, large
        LinearLayout hero = card(left, cur >= 0 ? "Now" : "Next prayer");
        LinearLayout hrow = new LinearLayout(this);
        hrow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mosque = new ImageView(this);
        mosque.setImageResource(R.drawable.ic_prayer);
        mosque.setColorFilter(onAccent);
        mosque.setPadding(dp(16), dp(16), dp(16), dp(16));
        mosque.setBackground(Ui.shape(this, accent, 40, 0, 0));
        hrow.addView(mosque, new LinearLayout.LayoutParams(dp(80), dp(80)));
        LinearLayout hw = new LinearLayout(this);
        hw.setOrientation(LinearLayout.VERTICAL);
        hw.setPadding(dp(20), 0, 0, 0);
        int show = cur >= 0 ? cur : (int) next[0];
        long showAt = cur >= 0 ? t[cur] : next[1];
        TextView name = Ui.text(this, Prayer.label(this, show) + "  " + Prayer.clock(showAt), 40, R.attr.cFg);
        name.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        name.setSingleLine(true);
        hw.addView(name);
        TextView when = Ui.text(this, cur >= 0 ? "Its time began " + Prayer.in(now - t[cur]) + " ago"
                : "In " + Prayer.in(next[1] - now), 19, R.attr.cAccent);
        hw.addView(when);
        hrow.addView(hw, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        hero.addView(hrow);

        // ---- today's six times
        LinearLayout list = card(left, "Today  ·  " + new SimpleDateFormat("EEEE, MMMM d", Locale.US).format(new Date(now)));
        for (int i = 0; i < 6; i++) {
            boolean isNext = i == show, past = t[i] > 0 && t[i] < now && !isNext;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), 0, dp(16), 0);
            if (isNext) row.setBackground(Ui.shape(this, accent, 16, 0, 0));
            TextView n = Ui.text(this, Prayer.label(this, i), 21, R.attr.cFg);
            TextView v = Ui.text(this, t[i] == 0 ? "–" : Prayer.clock(t[i]), 21, R.attr.cFg);
            if (isNext) { n.setTextColor(onAccent); v.setTextColor(onAccent); }
            else if (past || i == Prayer.SUNRISE) { n.setAlpha(0.55f); v.setAlpha(0.55f); }
            row.addView(n, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(v);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
            lp.setMargins(0, dp(2), 0, 0);
            list.addView(row, lp);
        }
        long[] sun = t;
        TextView sunline = Ui.text(this, "Sunset " + Prayer.clock(sun[Prayer.MAGHRIB]) + "  ·  day length "
                + Prayer.in(sun[Prayer.MAGHRIB] - sun[Prayer.SUNRISE]).replace(" min", "m").replace(" h ", "h "), 15, R.attr.cMuted);
        sunline.setPadding(dp(16), dp(10), 0, 0);
        list.addView(sunline);

        // ---- Hijri date and the Qibla
        LinearLayout hij = card(right, "Islamic date");
        LinearLayout hjr = new LinearLayout(this);
        hjr.setGravity(Gravity.CENTER_VERTICAL);
        ImageView moon = new ImageView(this);
        moon.setImageResource(R.drawable.ic_moon);
        moon.setColorFilter(accent);
        hjr.addView(moon, new LinearLayout.LayoutParams(dp(36), dp(36)));
        String hText = Prayer.hijriText(this, now);
        TextView hd = Ui.text(this, hText.isEmpty() ? "Not available on this unit" : hText, 26, R.attr.cFg);
        hd.setPadding(dp(14), 0, 0, 0);
        hjr.addView(hd);
        hij.addView(hjr);
        if (Prayer.isRamadan(this)) {
            TextView rm = Ui.text(this, "Ramadan Mubarak  ·  Sehri ends " + Prayer.clock(t[Prayer.FAJR]) + "  ·  Iftar "
                    + Prayer.clock(t[Prayer.MAGHRIB]), 16, R.attr.cAccent);
            rm.setPadding(0, dp(10), 0, 0);
            hij.addView(rm);
        }
        hij.addView(sub("The moon sighting can differ by a day: move the date"));
        LinearLayout adj = new LinearLayout(this);
        int ha = Prayer.hijriAdjust(this);
        for (int d = -1; d <= 1; d++) {
            final int k = d;
            TextView p = Ui.pill(this, d == 0 ? "As calculated" : d < 0 ? "One day back" : "One day on", d == ha);
            p.setTag("hj" + d);
            p.setOnClickListener(v -> { prefs.edit().putInt("pr_hijri", k).apply(); Diag.log("prayer", "hijri " + k); build(); refocus("hj" + k); });
            adj.addView(p, Ui.pillParams(this, d == -1 ? 0 : 8));
        }
        hij.addView(scrollRow(adj));

        LinearLayout qib = card(right, "Qibla");
        LinearLayout qr = new LinearLayout(this);
        qr.setGravity(Gravity.CENTER_VERTICAL);
        int bearing = (int) Math.round(qibla(at[0], at[1]));
        TextView qt = Ui.text(this, bearing + "° from north  ·  " + compassWord(bearing), 26, R.attr.cFg);
        qr.addView(qt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView open = Ui.pill(this, "Open the compass", true);
        open.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_compass, 0, 0, 0);
        open.setCompoundDrawablePadding(dp(10));
        open.setTag("compass");
        open.setOnClickListener(v -> startActivity(new Intent(this, CompassActivity.class)
                .putExtra(CompassActivity.LAT, at[0]).putExtra(CompassActivity.LON, at[1])));
        qr.addView(open, Ui.pillParams(this, 10));
        qib.addView(qr);

        // ---- the choices
        LinearLayout set = card(right, "How the times are worked out");
        set.addView(sub("Method"));
        LinearLayout methods = new LinearLayout(this);
        String m = Prayer.method(this);
        for (int i = 0; i < Prayer.METHODS.length; i++) {
            final String key = (String) Prayer.METHODS[i][0];
            TextView p = Ui.pill(this, (String) Prayer.METHODS[i][1], key.equals(m));
            p.setTag("m" + key);
            p.setOnClickListener(v -> { prefs.edit().putString("pr_method", key).apply(); Diag.log("prayer", "method " + key); build(); refocus("m" + key); });
            methods.addView(p, Ui.pillParams(this, i == 0 ? 0 : 8));
        }
        set.addView(scrollRow(methods));
        set.addView(sub("Asr"));
        LinearLayout asr = new LinearLayout(this);
        boolean han = Prayer.hanafi(this);
        TextView h1 = Ui.pill(this, "Hanafi (later)", han), h2 = Ui.pill(this, "Shafi, Maliki, Hanbali", !han);
        h1.setTag("asr_h"); h2.setTag("asr_s");
        h1.setOnClickListener(v -> { prefs.edit().putString("pr_asr", "hanafi").apply(); build(); refocus("asr_h"); });
        h2.setOnClickListener(v -> { prefs.edit().putString("pr_asr", "shafi").apply(); build(); refocus("asr_s"); });
        asr.addView(h1, Ui.pillParams(this, 0));
        asr.addView(h2, Ui.pillParams(this, 8));
        set.addView(scrollRow(asr));
        set.addView(sub("On the home screen"));
        LinearLayout home = new LinearLayout(this);
        home.addView(flagPill("f_prayer", "Next prayer", true), Ui.pillParams(this, 0));
        home.addView(flagPill("f_prayer_alert", "Reminder", true), Ui.pillParams(this, 8));
        home.addView(flagPill("f_prayer_sound", "Sound", false), Ui.pillParams(this, 8));
        set.addView(scrollRow(home));
        TextView note = Ui.text(this, "Worked out on the unit from where the car last was (to about 10 km). The reminder shows "
                + "at the top of the home screen when a prayer's time begins; the sound is a short soft tone.", 14, R.attr.cMuted);
        note.setPadding(0, dp(12), 0, 0);
        set.addView(note);

        if (focusTag != null) refocus(focusTag);
    }

    private TextView flagPill(String key, String label, boolean def) {
        boolean on = ThemeStore.flag(this, key, def);
        TextView p = Ui.pill(this, label + (on ? ": On" : ": Off"), on);
        p.setTag(key);
        p.setOnClickListener(v -> {
            ThemeStore.setFlag(this, key, !on);
            Diag.log("prayer", key + (on ? " off" : " on"));
            build();
            refocus(key);
        });
        return p;
    }

    private void refocus(Object tag) {
        View v = page.findViewWithTag(tag);
        if (v != null) v.requestFocus();
    }

    /** The direction of the Kaaba from here, in degrees clockwise from true north. */
    static double qibla(double lat, double lon) {
        double kl = Math.toRadians(21.4225), kn = Math.toRadians(39.8262), la = Math.toRadians(lat), dl = kn - Math.toRadians(lon);
        double b = Math.toDegrees(Math.atan2(Math.sin(dl), Math.cos(la) * Math.tan(kl) - Math.sin(la) * Math.cos(dl)));
        return (b + 360) % 360;
    }

    private static String compassWord(int deg) {
        String[] w = {"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"};
        return w[Math.round(deg / 45f) % 8].replace("north", "N").replace("south", "S").replace("east", "E").replace("west", "W")
                .replace("-", "");
    }

    private LinearLayout column() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }

    private LinearLayout card(LinearLayout parent, String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(22), dp(16), dp(22), dp(18));
        c.setBackgroundResource(R.drawable.card_bg);
        TextView t = Ui.text(this, title.toUpperCase(Locale.US), 13, R.attr.cMuted);
        t.setLetterSpacing(0.16f);
        t.setPadding(0, 0, 0, dp(10));
        c.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(12), 0, 0);
        parent.addView(c, lp);
        return c;
    }

    private TextView sub(String s) {
        TextView t = Ui.text(this, s, 15, R.attr.cMuted);
        t.setPadding(0, dp(12), 0, dp(6));
        return t;
    }

    private View scrollRow(LinearLayout row) {
        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setHorizontalScrollBarEnabled(false);
        h.addView(row);
        return h;
    }
}
