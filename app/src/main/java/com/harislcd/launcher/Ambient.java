package com.harislcd.launcher;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 2.29, the parked clock: after some minutes (Car LCD settings; 5 by default) standing still on the home screen with
 * nobody touching it, a calm screen like a bedside clock: the time large and thin, the date and the Hijri date, the
 * next prayer, the weather and the song playing, on a deep night-blue. The whole block drifts a little each minute.
 * The home screen under it stops drawing. A tap, any key, moving off, reversing or leaving the home screen ends it.
 * At night (the car's lights on) the backlight is turned down.
 */
final class Ambient {
    private final Activity a;
    private FrameLayout view;
    private LinearLayout block;
    private TextView time, ampm, date, prayer, weather, song;
    private long shownAt;

    Ambient(Activity a) { this.a = a; }

    private int dp(float v) { return Ui.dp(a, v); }

    boolean isShown() { return view != null; }

    static int minutes(Activity a) { return a.getSharedPreferences("carlcd", Activity.MODE_PRIVATE).getInt("ambient_min", 5); }

    void show() {
        if (view != null) return;
        FrameLayout decor = (FrameLayout) a.getWindow().getDecorView();
        view = new FrameLayout(a);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF0A1226, 0xFF050810, 0xFF000000});
        view.setBackground(bg);
        view.setClickable(true);
        view.setOnClickListener(v -> hide());
        view.setContentDescription("Parked clock. Tap to return");
        block = new LinearLayout(a);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout clock = new LinearLayout(a);
        clock.setGravity(Gravity.BOTTOM);
        time = text(190, 0xFFF2F5FA, "sans-serif-thin");
        time.setIncludeFontPadding(false);
        clock.addView(time);
        ampm = text(40, 0xFF8FA0BE, "sans-serif-light");
        ampm.setPadding(dp(14), 0, 0, dp(28));
        clock.addView(ampm);
        block.addView(clock);
        date = text(28, 0xFFC9D3E6, "sans-serif-light");
        date.setPadding(0, dp(4), 0, 0);
        block.addView(date);
        LinearLayout info = new LinearLayout(a);
        info.setGravity(Gravity.CENTER_VERTICAL);
        info.setPadding(0, dp(40), 0, 0);
        prayer = item(info, R.drawable.ic_prayer);
        weather = item(info, R.drawable.ic_sun);
        block.addView(info);
        song = text(22, 0xFF8FA0BE, "sans-serif");
        song.setPadding(0, dp(22), 0, 0);
        song.setSingleLine(true);
        song.setEllipsize(android.text.TextUtils.TruncateAt.END);
        song.setMaxWidth(dp(1000));
        block.addView(song);
        view.addView(block, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        view.setAlpha(0f);
        decor.addView(view, new FrameLayout.LayoutParams(-1, -1));
        view.animate().alpha(1f).setDuration(1200).withEndAction(() -> {
            if (view != null) a.findViewById(android.R.id.content).setVisibility(View.INVISIBLE);   // the scene stops drawing
        });
        shownAt = System.currentTimeMillis();
        if (ThemeStore.lightsOn(a)) {
            WindowManager.LayoutParams lp = a.getWindow().getAttributes();
            lp.screenBrightness = 0.15f;
            a.getWindow().setAttributes(lp);
        }
        Diag.log("ambient", "on");
    }

    /** Every second while shown: the clock, and once a minute a small drift of the whole block. */
    void update(String temp, String cond, int weatherCode, String playing, double lat, double lon) {
        if (view == null) return;
        Date now = new Date();
        time.setText(new SimpleDateFormat("h:mm", Locale.US).format(now));
        ampm.setText(new SimpleDateFormat("a", Locale.US).format(now));
        String h = Prayer.hijriText(a, now.getTime());
        date.setText(new SimpleDateFormat("EEEE, MMMM d", Locale.US).format(now) + (h.isEmpty() ? "" : "   ·   " + h));
        long[] next = Prayer.next(a, lat, lon, now.getTime());
        int cur = Prayer.current(a, lat, lon, now.getTime(), 20 * 60_000L);
        prayer.setText(cur >= 0 ? "Time for " + Prayer.label(a, cur)
                : Prayer.label(a, (int) next[0]) + " " + Prayer.clock(next[1]) + "  ·  in " + Prayer.in(next[1] - now.getTime()));
        boolean hasWeather = temp != null && !temp.isEmpty() && !temp.startsWith("--");
        ((View) weather.getParent()).setVisibility(hasWeather ? View.VISIBLE : View.GONE);
        if (hasWeather) {
            weather.setText(temp + "  " + (cond == null ? "" : cond));
            ImageView wi = (ImageView) ((ViewGroup) weather.getParent()).getChildAt(0);
            wi.setImageResource(weatherCode >= 51 ? R.drawable.ic_cloud_rain : WeatherClient.isSunny(weatherCode) ? R.drawable.ic_sun : R.drawable.ic_cloud);
        }
        song.setVisibility(playing == null || playing.isEmpty() ? View.GONE : View.VISIBLE);
        if (playing != null) song.setText("♪  " + playing);
        long min = (System.currentTimeMillis() - shownAt) / 60_000;
        // a slow walk round a small circle, one step a minute
        float ang = (float) (min * 0.9);
        block.animate().translationX((float) Math.cos(ang) * dp(40)).translationY((float) Math.sin(ang) * dp(26)).setDuration(4000).start();
    }

    void hide() {
        if (view == null) return;
        View v = view;
        view = null;
        a.findViewById(android.R.id.content).setVisibility(View.VISIBLE);
        WindowManager.LayoutParams lp = a.getWindow().getAttributes();
        if (lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF) {
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
            a.getWindow().setAttributes(lp);
        }
        v.setClickable(false);
        v.animate().cancel();
        v.animate().alpha(0f).setDuration(350).withEndAction(() -> ((ViewGroup) a.getWindow().getDecorView()).removeView(v)).start();
        Diag.log("ambient", "off");
    }

    private TextView text(float sp, int color, String family) {
        TextView t = new TextView(a);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(family, Typeface.NORMAL));
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private TextView item(LinearLayout parent, int icon) {
        LinearLayout box = new LinearLayout(a);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(22), dp(12), dp(26), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x1AFFFFFF);
        g.setCornerRadius(dp(30));
        g.setStroke(dp(1), 0x26FFFFFF);
        box.setBackground(g);
        ImageView i = new ImageView(a);
        i.setImageResource(icon);
        i.setColorFilter(0xFFE8C77A);
        box.addView(i, new LinearLayout.LayoutParams(dp(28), dp(28)));
        TextView t = text(24, 0xFFE6ECF5, "sans-serif-light");
        t.setPadding(dp(14), 0, 0, 0);
        box.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(parent.getChildCount() == 0 ? 0 : dp(18), 0, 0, 0);
        parent.addView(box, lp);
        return t;
    }
}
