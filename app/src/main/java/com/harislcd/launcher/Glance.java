package com.harislcd.launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.29: what the home screen adds on top of every layout: the next prayer as a small chip under the date ("Asr 3:32 PM
 * · in 47 min"; "Asr now" for 20 minutes after it begins; Sehri / Iftar in Ramadan), a tap on it opens the prayer
 * page; and a banner that slides in at the top at prayer time and when rain is coming (once each), a tap opens the
 * prayer page or the forecast. Built in code so it is the same in all 37 themes and both dynamic layouts; the chip is
 * put under the date where that is free, else in the nearest free spot (like the pen button).
 */
final class Glance {
    private final Activity a;
    private final FrameLayout content;
    private final Runnable place = this::placeChip;     // one Runnable, so release() can take it back (2.35)
    private LinearLayout chip;
    private TextView chipText;
    private int fullW, shortW;          // the chip's width with the countdown, and without it (where the full one has no room)
    private boolean compact;
    private View banner;
    private ToneGenerator tone;
    private int lastAlerted = -1;
    private long lastAlertDay = -1;
    private final List<View> skip = new ArrayList<>();
    private final List<Rect> panels = new ArrayList<>();   // cards: the chip goes inside one or beside it, never across its edge

    Glance(Activity a, FrameLayout content) {
        this.a = a;
        this.content = content;
        show = a.getSharedPreferences("carlcd", Activity.MODE_PRIVATE).getString("glance_show", "prayer");
        if (index(show) < 0) show = "prayer";
        if (!show.equals("prayer") || ThemeStore.flag(a, "f_prayer", true)) addChip();
    }

    // ---------- what the chip shows (2.31: hold it, or hold OK on the remote, to choose) ----------

    /** key, name in the chooser, icon. */
    static final Object[][] SHOWS = {
            {"prayer", "Next prayer", R.drawable.ic_prayer},
            {"trip", "This trip: distance", R.drawable.ic_nav},
            {"drive", "This trip: time driving", R.drawable.ic_nav},
            {"avg", "This trip: average speed", R.drawable.ic_speed},
            {"temp", "Outside temperature", R.drawable.ic_cloud},
            {"coolant", "Engine: coolant (OBD adapter)", R.drawable.ic_engine},
            {"volts", "Engine: battery (OBD adapter)", R.drawable.ic_engine},
            {"rpm", "Engine: RPM (OBD adapter)", R.drawable.ic_engine},
    };
    private String show;
    private String temp = "", cond = "";
    private long obdAsked;

    private static int index(String key) {
        for (int i = 0; i < SHOWS.length; i++) if (SHOWS[i][0].equals(key)) return i;
        return -1;
    }

    private boolean engine() { return show.equals("coolant") || show.equals("volts") || show.equals("rpm"); }

    /** The weather the home screen has, for "Outside temperature". */
    void setWeather(String temp, String cond) {
        this.temp = temp == null ? "" : temp;
        this.cond = cond == null ? "" : cond;
    }

    private void choose() {
        String[] names = new String[SHOWS.length];
        for (int i = 0; i < SHOWS.length; i++) names[i] = (String) SHOWS[i][1];
        new androidx.appcompat.app.AlertDialog.Builder(a).setTitle("Show on this tile")
                .setSingleChoiceItems(names, index(show), (d, w) -> {
                    d.dismiss();
                    String k = (String) SHOWS[w][0];
                    if (k.equals(show)) return;
                    show = k;
                    a.getSharedPreferences("carlcd", Activity.MODE_PRIVATE).edit().putString("glance_show", k).apply();
                    Diag.log("glance", "shows " + k);
                    if (chip != null) { content.removeView(chip); chip = null; chipText = null; }
                    compact = false;
                    addChip();
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void open() {
        Class<?> page = show.equals("prayer") ? PrayerActivity.class : show.equals("temp") ? ForecastActivity.class
                : engine() ? EngineActivity.class : DriveActivity.class;
        Diag.log("glance", "opened " + page.getSimpleName());
        a.startActivity(new Intent(a, page));
    }

    /** The chip's words for a mode other than the prayer: the full form, or the short form where space is tight. */
    private String words(boolean full) {
        switch (show) {
            case "trip": {
                String km = String.format(java.util.Locale.US, Trip.metres < 100_000 ? "%.1f km" : "%.0f km", Trip.metres / 1000.0);
                return full ? "This trip  " + km : "Trip " + km;
            }
            case "drive": {
                long min = Trip.driveMs / 60_000;
                String t = min >= 60 ? (min / 60) + " h " + String.format(java.util.Locale.US, "%02d", min % 60) + " min" : min + " min";
                return full ? "Driving  " + t : t;
            }
            case "avg": {
                double v = Trip.avgKmh();
                String t = v > 0 ? Math.round(v) + " km/h" : "\u2014 km/h";
                return full ? "Average  " + t : "Avg " + t;
            }
            case "temp":
                if (temp.isEmpty()) return full ? "Outside  \u2014" : "\u2014";
                return full && !cond.isEmpty() ? "Outside " + temp + "  \u00b7  " + cond : "Outside " + temp;
            default: {
                String name = show.equals("coolant") ? "Coolant" : show.equals("volts") ? "Battery" : "RPM";
                double v = Obd.value(show);
                if (!Obd.chosen(a)) return full ? name + "  \u00b7  tap to set up" : name + " \u2014";
                if (Double.isNaN(v)) return full ? name + "  \u2014  \u00b7  " + (Obd.connected() ? "no reading" : "not connected") : name + " \u2014";
                String t = show.equals("coolant") ? Math.round(v) + " \u00b0C" : show.equals("volts")
                        ? String.format(java.util.Locale.US, "%.1f V", v) : String.format(java.util.Locale.US, "%,d", Math.round(v));
                return show.equals("rpm") ? t + " rpm" : name + "  " + t;
            }
        }
    }

    private int dp(float v) { return Ui.dp(a, v); }

    /** Views the chip's free-spot search ignores (the pen button, which finds its own place after the chip). */
    void ignore(View v) { if (v != null) skip.add(v); }

    boolean onChip(float rawX, float rawY) {
        if (chip == null || chip.getVisibility() != View.VISIBLE) return false;
        int[] l = new int[2];
        chip.getLocationOnScreen(l);
        return rawX >= l[0] && rawX < l[0] + chip.getWidth() && rawY >= l[1] && rawY < l[1] + chip.getHeight();
    }

    // ---------- the chip ----------

    private void addChip() {
        int fg = ThemeStore.color(a, R.attr.cFg), card = ThemeStore.color(a, R.attr.cCard), hair = ThemeStore.color(a, R.attr.cHair);
        int accent = ThemeStore.color(a, R.attr.cAccent);
        chip = new LinearLayout(a);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(dp(14), 0, dp(18), 0);
        chip.setBackground(Ui.focusable(a, card, 24, 1, hair));
        chip.setElevation(dp(3));
        chip.setFocusable(true);
        chip.setClickable(true);
        chip.setOnClickListener(v -> open());
        chip.setOnLongClickListener(v -> { choose(); return true; });
        if (!show.equals("prayer")) Trip.load(a);
        ImageView icon = new ImageView(a);
        icon.setImageResource((Integer) SHOWS[index(show)][2]);
        icon.setColorFilter(accent);
        chip.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));
        chipText = new TextView(a);
        chipText.setTextColor(fg);
        chipText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        chipText.setSingleLine(true);
        chipText.setPadding(dp(10), 0, 0, 0);
        chip.addView(chipText, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // a fixed width (the longest text it can show), so it never grows over something after it was placed
        Paint p = new Paint();
        p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 17, a.getResources().getDisplayMetrics()));
        boolean ramadan = Prayer.isRamadan(a);
        String[] widest = {ramadan ? "Sehri ends 12:59 AM  ·  in 10 h 59 min" : "Maghrib 12:59 PM  ·  in 10 h 59 min",
                ramadan ? "Sehri ends 12:59 AM" : "Maghrib 12:59 PM"};
        switch (show) {
            case "trip": widest = new String[]{"This trip  888.8 km", "Trip 888.8 km"}; break;
            case "drive": widest = new String[]{"Driving  88 h 88 min", "88 h 88 min"}; break;
            case "avg": widest = new String[]{"Average  188 km/h", "Avg 188 km/h"}; break;
            case "temp": widest = new String[]{"Outside 48°  ·  Thunderstorm", "Outside 48°"}; break;
            case "prayer": break;
            default: widest = new String[]{"Battery  \u2014  ·  not connected", "Battery \u2014"};
        }
        float longest = p.measureText(widest[0]);
        float shortest = p.measureText(widest[1]);
        fullW = Math.round(longest) + dp(14 + 24 + 10 + 18 + 4);
        shortW = Math.round(shortest) + dp(14 + 24 + 10 + 18 + 4);
        content.addView(chip, new FrameLayout.LayoutParams(fullW, dp(44), Gravity.TOP | Gravity.START));
        chip.setVisibility(View.INVISIBLE);
        content.postDelayed(place, 250);       // before the pen (350 ms), which then keeps clear of it
    }

    void tick(double lat, double lon) {
        long now = System.currentTimeMillis();
        int cur = Prayer.current(a, lat, lon, now, 20 * 60_000L);
        long[] next = Prayer.next(a, lat, lon, now);
        if (chipText != null && !show.equals("prayer")) {
            if (engine() && Obd.chosen(a) && now - obdAsked > 10_000) { obdAsked = now; Obd.start(a); }
            String s = words(!compact);
            if (!s.contentEquals(chipText.getText())) {
                chipText.setText(s);
                chip.setContentDescription(s + ". Tap to open, hold to choose what this shows");
            }
        } else if (chipText != null) {
            String s = cur >= 0 ? Prayer.label(a, cur) + " now" + (compact ? "" : "  ·  " + Prayer.clock(Prayer.times(a, lat, lon, now)[cur]))
                    : Prayer.label(a, (int) next[0]) + " " + Prayer.clock(next[1]) + (compact ? "" : "  ·  in " + Prayer.in(next[1] - now));
            if (!s.contentEquals(chipText.getText())) {
                chipText.setText(s);
                chip.setContentDescription("Next prayer: " + s + ". Tap for all prayer times, hold to choose what this shows");
            }
        }
        // the banner at the start of a prayer (not Sunrise), once, while the home screen is in front
        if (cur >= 0 && ThemeStore.flag(a, "f_prayer_alert", true)) {
            long start = Prayer.times(a, lat, lon, now)[cur];
            long day = start / 86400_000L;
            if (now - start < 2 * 60_000L && (cur != lastAlerted || day != lastAlertDay)) {
                lastAlerted = cur;
                lastAlertDay = day;
                Diag.log("prayer", "time for " + Prayer.NAMES[cur]);
                showBanner(R.drawable.ic_prayer, "Time for " + Prayer.label(a, cur), Prayer.clock(start) + "  ·  tap for all prayer times",
                        this::openPrayers);
                if (ThemeStore.flag(a, "f_prayer_sound", false)) chime();
            }
        }
    }

    private void openPrayers() {
        Diag.log("prayer", "page opened");
        a.startActivity(new Intent(a, PrayerActivity.class));
    }

    private void chime() {
        try {
            if (tone == null) tone = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70);
            tone.startTone(ToneGenerator.TONE_PROP_ACK, 600);
        } catch (Exception e) { Diag.err("prayer", "chime", e); }
    }

    void release() {
        if (tone != null) { tone.release(); tone = null; }
        content.removeCallbacks(place);
    }

    private void placeChip() {
        if (chip == null || content.getWidth() == 0) return;
        int cw = content.getWidth(), ch = content.getHeight();
        List<Rect> taken = new ArrayList<>();
        panels.clear();
        collect(content, taken, cw * ch);
        // the full chip where it fits, else the short one (the prayer and its time, no countdown)
        for (int w : new int[]{fullW, shortW}) {
            int[] at = spot(taken, w, cw, ch);
            if (at == null) continue;
            boolean c = w == shortW;
            if (c != compact) { compact = c; chipText.setText(""); }
            chip.getLayoutParams().width = w;
            chip.requestLayout();
            chip.setX(at[0]);
            chip.setY(at[1]);
            chip.setVisibility(View.VISIBLE);
            return;
        }
        chip.setVisibility(View.GONE);
        Diag.log("prayer", "no room for the chip");
    }

    private int[] spot(List<Rect> taken, int w, int cw, int ch) {
        int h = dp(44), gap = dp(10);
        View date = a.findViewById(R.id.txt_date);
        int x = -1, y = -1;
        Rect d = date != null && date.getVisibility() == View.VISIBLE ? rectOf(date) : null;
        if (d != null) {
            // just under the date, lined up with its text: on its left edge, or its right edge where the date is right-aligned
            boolean right = d.centerX() > cw * 0.6f;
            int tx = right ? d.right - w : d.left;
            int[] ys = {d.bottom + dp(8), d.top - h - dp(8)};
            for (int ty : ys) {
                if (free(taken, tx, ty, w, h, gap / 2, cw, ch)) { x = tx; y = ty; break; }
            }
        }
        if (x < 0) {
            // the nearest free spot to the date (or to the top left)
            int wantX = d != null ? d.left : dp(24), wantY = d != null ? d.bottom + dp(8) : dp(24);
            long best = Long.MAX_VALUE;
            for (int ty = dp(8); ty + h <= ch - dp(8); ty += dp(8)) {
                for (int tx = dp(8); tx + w <= cw - dp(8); tx += dp(8)) {
                    long dd = (long) (tx - wantX) * (tx - wantX) + (long) (ty - wantY) * (ty - wantY) * 3;
                    if (dd >= best || !free(taken, tx, ty, w, h, gap, cw, ch)) continue;
                    best = dd; x = tx; y = ty;
                }
            }
        }
        return x < 0 ? null : new int[]{x, y};
    }

    private boolean free(List<Rect> taken, int x, int y, int w, int h, int gap, int cw, int ch) {
        if (x < 0 || y < 0 || x + w > cw || y + h > ch) return false;
        Rect r = new Rect(x - gap, y - gap, x + w + gap, y + h + gap);
        for (Rect t : taken) if (Rect.intersects(r, t)) return false;
        Rect c = new Rect(x, y, x + w, y + h);
        for (Rect p : panels) {
            if (!Rect.intersects(r, p)) continue;
            Rect in = new Rect(p);
            in.inset(gap / 2, gap / 2);
            if (!in.contains(c)) return false;            // across a card's edge
        }
        return true;
    }

    private Rect rectOf(View v) {
        int[] at = new int[2], base = new int[2];
        v.getLocationInWindow(at);
        content.getLocationInWindow(base);
        return new Rect(at[0] - base[0], at[1] - base[1], at[0] - base[0] + v.getWidth(), at[1] - base[1] + v.getHeight());
    }

    /** What the layout's controls, words and pictures take (as the pen button's search does). */
    private void collect(View v, List<Rect> out, int screenArea) {
        if (v == chip || v == banner || skip.contains(v) || v.getVisibility() != View.VISIBLE || v.getWidth() == 0) return;
        if (v instanceof ViewGroup && !(v.isClickable() || v.isFocusable())) {
            ViewGroup g = (ViewGroup) v;
            if (g.getBackground() != null && g != content && g.getWidth() * g.getHeight() < screenArea * 0.45f
                    && !(g.getBackground() instanceof android.graphics.drawable.ColorDrawable
                    && ((android.graphics.drawable.ColorDrawable) g.getBackground()).getAlpha() == 0)) panels.add(rectOf(g));
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out, screenArea);
            return;
        }
        if (v instanceof SceneView || v instanceof BackdropView) return;
        boolean thing = v.isClickable() || v.isFocusable() || v instanceof TextView || v instanceof ImageView
                || v instanceof CarView || v instanceof GaugeView || v instanceof DialClockView;
        if (!thing || v.getWidth() * v.getHeight() > screenArea * 0.45f) return;
        // a TextView's box is often far wider than its words (match_parent): only its text counts
        Rect r = rectOf(v);
        if (v instanceof TextView && !(v.isClickable() || v.isFocusable())) {
            TextView t = (TextView) v;
            float tw = t.getPaint().measureText(t.getText().toString()) + t.getTotalPaddingLeft() + t.getTotalPaddingRight();
            if (tw < r.width()) {
                int g = t.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK;
                if (g == Gravity.RIGHT || g == Gravity.END) r.left = r.right - Math.round(tw);
                else if (g == Gravity.CENTER_HORIZONTAL) { int c = r.centerX(); r.left = c - Math.round(tw / 2); r.right = c + Math.round(tw / 2); }
                else r.right = r.left + Math.round(tw);
            }
        }
        out.add(r);
    }

    // ---------- the banner ----------

    void showBanner(int icon, String title, String line, Runnable onTap) {
        if (banner != null) { content.removeView(banner); banner = null; }
        int fg = ThemeStore.color(a, R.attr.cFg), muted = ThemeStore.color(a, R.attr.cMuted), card = ThemeStore.color(a, R.attr.cCard);
        int accent = ThemeStore.color(a, R.attr.cAccent), onAccent = ThemeStore.color(a, R.attr.cOnAccent), hair = ThemeStore.color(a, R.attr.cHair);
        LinearLayout b = new LinearLayout(a);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(dp(14), dp(12), dp(26), dp(12));
        b.setBackground(Ui.focusable(a, card | 0xFF000000, 22, 1, hair));
        b.setElevation(dp(14));
        b.setClickable(true);
        b.setFocusable(true);
        ImageView i = new ImageView(a);
        i.setImageResource(icon);
        i.setColorFilter(onAccent);
        int p = dp(11);
        i.setPadding(p, p, p, p);
        i.setBackground(Ui.shape(a, accent, 26, 0, 0));
        b.addView(i, new LinearLayout.LayoutParams(dp(52), dp(52)));
        LinearLayout words = new LinearLayout(a);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(dp(16), 0, 0, 0);
        TextView t = new TextView(a);
        t.setText(title);
        t.setTextColor(fg);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        words.addView(t);
        TextView l = new TextView(a);
        l.setText(line);
        l.setTextColor(muted);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        words.addView(l);
        b.addView(words);
        b.setContentDescription(title + ". " + line);
        final View me = b;
        b.setOnClickListener(v -> { hideBanner(me); if (onTap != null) onTap.run(); });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = dp(14);
        content.addView(b, lp);
        banner = b;
        b.setTranslationY(-dp(120));
        b.setAlpha(0f);
        b.animate().translationY(0).alpha(1f).setDuration(420).setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
        b.postDelayed(() -> hideBanner(me), 15_000);
    }

    private void hideBanner(View b) {
        if (b == null || b.getParent() == null) return;
        if (banner == b) banner = null;
        b.setClickable(false);
        b.animate().translationY(-dp(120)).alpha(0f).setDuration(300).withEndAction(() -> content.removeView(b)).start();
    }

    boolean onBanner(float rawX, float rawY) {
        if (banner == null) return false;
        int[] l = new int[2];
        banner.getLocationOnScreen(l);
        return rawX >= l[0] && rawX < l[0] + banner.getWidth() && rawY >= l[1] && rawY < l[1] + banner.getHeight();
    }
}
