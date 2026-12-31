package com.harislcd.launcher;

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

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 2.29: the weather in full, opened by a tap on the weather on the home screen: now (feels like, humidity, wind), the
 * next 24 hours with the chance of rain, and seven days. From Open-Meteo, like the home screen's (no key); one
 * request when the page opens.
 */
public class ForecastActivity extends AppCompatActivity {

    static final String LAT = "lat", LON = "lon";

    private LinearLayout page;
    private TextView status;

    private int dp(float v) { return Ui.dp(this, v); }

    @Override
    protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(Scale.wrap(base)); }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(ThemeStore.style(this, ThemeStore.theme(this)));
        ThemeStore.applyAccent(this);
        ThemeStore.applyNight(this);
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.screen_bg);
        root.setPadding(dp(28), dp(16), dp(28), 0);
        LinearLayout head = Ui.header(this, "WEATHER");
        TextView again = Ui.pill(this, "Refresh", false);
        again.setOnClickListener(v -> load());
        head.addView(again, Ui.pillParams(this, 10));
        root.addView(head);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, dp(4), 0, dp(24));
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        load();
    }

    private void load() {
        page.removeAllViews();
        status = Ui.text(this, "Getting the forecast…", 20, R.attr.cMuted);
        status.setPadding(dp(8), dp(40), 0, 0);
        page.addView(status);
        double[] at = Prayer.place(this);
        double lat = getIntent().getDoubleExtra(LAT, at[0]), lon = getIntent().getDoubleExtra(LON, at[1]);
        Diag.log("weather", "forecast page");
        new WeatherClient().forecast(lat, lon, new WeatherClient.Json() {
            @Override public void onJson(JSONObject root) {
                if (isFinishing()) return;
                try { show(root); }
                catch (Exception e) {
                    Diag.err("weather", "forecast", e);
                    // 2.35: show() had already emptied the page, so the message was set on a word no longer shown
                    page.removeAllViews();
                    status.setText("The forecast could not be read. Try Refresh.");
                    page.addView(status);
                }
            }
            @Override public void onError() {
                if (!isFinishing()) status.setText("No internet just now, so no forecast. Try Refresh when the unit is online.");
            }
        });
    }

    private void show(JSONObject root) throws Exception {
        page.removeAllViews();
        JSONObject cur = root.getJSONObject("current");
        int code = cur.getInt("weather_code");
        int accent = ThemeStore.color(this, R.attr.cAccent);

        // ---- now
        LinearLayout now = card("Now");
        LinearLayout nr = new LinearLayout(this);
        nr.setGravity(Gravity.CENTER_VERTICAL);
        ImageView big = icon(code, 72);
        nr.addView(big, new LinearLayout.LayoutParams(dp(72), dp(72)));
        TextView temp = Ui.text(this, Math.round(cur.getDouble("temperature_2m")) + "°", 64, R.attr.cFg);
        temp.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        temp.setPadding(dp(18), 0, dp(24), 0);
        nr.addView(temp);
        LinearLayout nw = new LinearLayout(this);
        nw.setOrientation(LinearLayout.VERTICAL);
        nw.addView(Ui.text(this, WeatherClient.describe(code), 26, R.attr.cFg));
        JSONObject daily = root.getJSONObject("daily");
        nw.addView(Ui.text(this, "Feels like " + Math.round(cur.getDouble("apparent_temperature")) + "°   ·   Humidity "
                + cur.getInt("relative_humidity_2m") + "%   ·   Wind " + Math.round(cur.getDouble("wind_speed_10m")) + " km/h", 17, R.attr.cMuted));
        nw.addView(Ui.text(this, "Sunrise " + hm(daily.getJSONArray("sunrise").getString(0)) + "   ·   Sunset "
                + hm(daily.getJSONArray("sunset").getString(0)), 17, R.attr.cMuted));
        nr.addView(nw);
        now.addView(nr);

        // ---- the next 24 hours
        LinearLayout hours = card("Next 24 hours");
        JSONObject hourly = root.getJSONObject("hourly");
        JSONArray ht = hourly.getJSONArray("time"), htemp = hourly.getJSONArray("temperature_2m");
        JSONArray hp = hourly.getJSONArray("precipitation_probability"), hc = hourly.getJSONArray("weather_code");
        String nowHour = cur.getString("time").substring(0, 13);
        int i0 = 0;
        for (int i = 0; i < ht.length(); i++) if (ht.getString(i).startsWith(nowHour)) { i0 = i; break; }
        LinearLayout row = new LinearLayout(this);
        for (int k = 0; k < 24 && i0 + k < ht.length(); k++) {
            int i = i0 + k;
            LinearLayout h = new LinearLayout(this);
            h.setOrientation(LinearLayout.VERTICAL);
            h.setGravity(Gravity.CENTER_HORIZONTAL);
            h.setPadding(dp(6), dp(10), dp(6), dp(10));
            if (k == 0) h.setBackground(Ui.shape(this, ThemeStore.color(this, R.attr.cTile), 18, 0, 0));
            TextView when = Ui.text(this, k == 0 ? "Now" : hour(ht.getString(i)), 15, R.attr.cMuted);
            when.setGravity(Gravity.CENTER);
            h.addView(when);
            ImageView ic = icon(hc.getInt(i), 34);
            if (WeatherClient.isSunny(hc.getInt(i)) && hourly.has("is_day") && hourly.getJSONArray("is_day").optInt(i, 1) == 0) {
                ic.setImageResource(R.drawable.ic_moon);                     // a clear night: the moon, not the sun
                ic.setColorFilter(ThemeStore.color(this, R.attr.cMuted));
            }
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(34), dp(34));
            ilp.setMargins(0, dp(8), 0, dp(6));
            h.addView(ic, ilp);
            TextView tv = Ui.text(this, Math.round(htemp.getDouble(i)) + "°", 21, R.attr.cFg);
            tv.setGravity(Gravity.CENTER);
            h.addView(tv);
            int pr = hp.isNull(i) ? 0 : hp.getInt(i);
            TextView rv = Ui.text(this, pr + "%", 14, pr >= 50 ? R.attr.cAccent : R.attr.cMuted);
            rv.setGravity(Gravity.CENTER);
            rv.setAlpha(pr >= 20 ? 1f : 0.6f);
            h.addView(rv);
            row.addView(h, new LinearLayout.LayoutParams(dp(82), LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(row);
        hours.addView(hs);

        // ---- seven days, with a bar from the week's lowest to its highest
        LinearLayout week = card("7 days");
        JSONArray dc = daily.getJSONArray("weather_code"), dmax = daily.getJSONArray("temperature_2m_max"), dmin = daily.getJSONArray("temperature_2m_min");
        JSONArray dRain = daily.getJSONArray("precipitation_probability_max"), dt = daily.getJSONArray("time");
        double lo = 99, hi = -99;
        for (int i = 0; i < dt.length(); i++) { lo = Math.min(lo, dmin.getDouble(i)); hi = Math.max(hi, dmax.getDouble(i)); }
        for (int i = 0; i < dt.length(); i++) {
            LinearLayout d = new LinearLayout(this);
            d.setGravity(Gravity.CENTER_VERTICAL);
            d.setPadding(dp(8), 0, dp(8), 0);
            d.addView(Ui.text(this, i == 0 ? "Today" : day(dt.getString(i)), 20, R.attr.cFg), new LinearLayout.LayoutParams(dp(150), LinearLayout.LayoutParams.WRAP_CONTENT));
            d.addView(icon(dc.getInt(i), 32), new LinearLayout.LayoutParams(dp(32), dp(32)));
            TextView cond = Ui.text(this, WeatherClient.describe(dc.getInt(i)), 18, R.attr.cMuted);
            cond.setPadding(dp(14), 0, 0, 0);
            cond.setSingleLine(true);
            d.addView(cond, new LinearLayout.LayoutParams(dp(220), LinearLayout.LayoutParams.WRAP_CONTENT));
            int pr = dRain.isNull(i) ? 0 : dRain.getInt(i);
            TextView rain = Ui.text(this, pr >= 20 ? pr + "% rain" : "", 17, R.attr.cAccent);
            d.addView(rain, new LinearLayout.LayoutParams(dp(120), LinearLayout.LayoutParams.WRAP_CONTENT));
            TextView l = Ui.text(this, Math.round(dmin.getDouble(i)) + "°", 20, R.attr.cMuted);
            l.setGravity(Gravity.END);
            d.addView(l, new LinearLayout.LayoutParams(dp(56), LinearLayout.LayoutParams.WRAP_CONTENT));
            d.addView(new RangeBar(this, (float) ((dmin.getDouble(i) - lo) / Math.max(1, hi - lo)),
                    (float) ((dmax.getDouble(i) - lo) / Math.max(1, hi - lo)), accent, ThemeStore.color(this, R.attr.cHair)),
                    new LinearLayout.LayoutParams(0, dp(10), 1f));
            TextView h = Ui.text(this, Math.round(dmax.getDouble(i)) + "°", 20, R.attr.cFg);
            d.addView(h, new LinearLayout.LayoutParams(dp(56), LinearLayout.LayoutParams.WRAP_CONTENT));
            ((LinearLayout.LayoutParams) h.getLayoutParams()).setMargins(dp(12), 0, 0, 0);
            ((LinearLayout.LayoutParams) l.getLayoutParams()).setMargins(0, 0, dp(12), 0);
            week.addView(d, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(54)));
        }
        TextView credit = Ui.text(this, "Weather from Open-Meteo.com", 13, R.attr.cMuted);
        credit.setPadding(dp(8), dp(14), 0, 0);
        page.addView(credit);
    }

    /** A rounded bar: the day's range within the week's. */
    private static final class RangeBar extends View {
        private final float a, b;
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int on, off;
        RangeBar(android.content.Context c, float a, float b, int on, int off) { super(c); this.a = a; this.b = b; this.on = on; this.off = off; }
        @Override protected void onDraw(android.graphics.Canvas c) {
            float h = getHeight(), w = getWidth(), r = h / 2;
            p.setColor(off);
            c.drawRoundRect(0, 0, w, h, r, r, p);
            p.setColor(on);
            c.drawRoundRect(a * (w - h), 0, b * (w - h) + h, h, r, r, p);
        }
    }

    private ImageView icon(int code, int size) {
        ImageView v = new ImageView(this);
        boolean wet = code >= 51, sunny = WeatherClient.isSunny(code);
        v.setImageResource(wet ? R.drawable.ic_cloud_rain : sunny ? R.drawable.ic_sun : R.drawable.ic_cloud);
        if (!sunny) v.setColorFilter(wet ? ThemeStore.color(this, R.attr.cAccent) : ThemeStore.color(this, R.attr.cMuted));
        return v;
    }

    private LinearLayout card(String title) {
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
        page.addView(c, lp);
        return c;
    }

    private static Date parse(String iso) throws Exception {
        return new SimpleDateFormat(iso.length() > 10 ? "yyyy-MM-dd'T'HH:mm" : "yyyy-MM-dd", Locale.US).parse(iso);
    }

    private static String hour(String iso) {
        try { return new SimpleDateFormat("h a", Locale.US).format(parse(iso)); } catch (Exception e) { return ""; }
    }

    private static String hm(String iso) {
        try { return new SimpleDateFormat("h:mm a", Locale.US).format(parse(iso)); } catch (Exception e) { return ""; }
    }

    private static String day(String iso) {
        try { return new SimpleDateFormat("EEEE", Locale.US).format(parse(iso)); } catch (Exception e) { return ""; }
    }
}
