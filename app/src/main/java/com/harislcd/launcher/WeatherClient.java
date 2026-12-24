package com.harislcd.launcher;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/** Fetches current weather from Open-Meteo (no API key). Falls back silently if offline. */
public class WeatherClient {

    public interface Callback {
        void onWeather(int tempC, int highC, int lowC, String condition, int weatherCode);
        void onError();
        /** 2.29: rain is likely within the next three hours (not raining now): how many hours ahead, and how likely (%). */
        default void onRainSoon(int hoursAhead, int probability) {}
    }

    public interface Json { void onJson(JSONObject root); void onError(); }

    /** 2.29: the whole forecast for the forecast page (now, the next 24 hours, 7 days). */
    public void forecast(final double lat, final double lon, final Json cb) {
        new Thread(() -> {
            try {
                JSONObject root = get("https://api.open-meteo.com/v1/forecast"
                        + "?latitude=" + lat + "&longitude=" + lon
                        + "&current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code"
                        + "&hourly=temperature_2m,precipitation_probability,weather_code,is_day"
                        + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset"
                        + "&timezone=auto&forecast_days=7");
                main.post(() -> cb.onJson(root));
            } catch (Exception e) {
                main.post(cb::onError);
            }
        }).start();
    }

    private static JSONObject get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", "CarLCD/1.0");
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream()))) {
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
        } finally {
            c.disconnect();
        }
        return new JSONObject(sb.toString());
    }

    private final Handler main = new Handler(Looper.getMainLooper());

    public void fetch(final double lat, final double lon, final Callback cb) {
        new Thread(() -> {
            try {
                String url = "https://api.open-meteo.com/v1/forecast"
                        + "?latitude=" + lat + "&longitude=" + lon
                        + "&current=temperature_2m,weather_code"
                        + "&daily=temperature_2m_max,temperature_2m_min"
                        + "&hourly=precipitation_probability"
                        + "&timezone=auto&forecast_days=2";
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                c.setRequestProperty("User-Agent", "CarLCD/1.0");
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream()))) {
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line);
                }
                c.disconnect();

                JSONObject root = new JSONObject(sb.toString());
                JSONObject cur = root.getJSONObject("current");
                int temp = (int) Math.round(cur.getDouble("temperature_2m"));
                int code = cur.getInt("weather_code");
                JSONObject daily = root.getJSONObject("daily");
                int high = (int) Math.round(daily.getJSONArray("temperature_2m_max").getDouble(0));
                int low = (int) Math.round(daily.getJSONArray("temperature_2m_min").getDouble(0));
                final String cond = describe(code);
                // rain within three hours: the first coming hour at 60% or more, when it is not raining now
                int rainIn = -1, rainP = 0;
                try {
                    String nowHour = cur.getString("time").substring(0, 13);
                    org.json.JSONArray ht = root.getJSONObject("hourly").getJSONArray("time");
                    org.json.JSONArray hp = root.getJSONObject("hourly").getJSONArray("precipitation_probability");
                    int i0 = -1;
                    for (int i = 0; i < ht.length(); i++) if (ht.getString(i).startsWith(nowHour)) { i0 = i; break; }
                    boolean wetNow = code >= 51;
                    for (int k = 1; !wetNow && i0 >= 0 && k <= 3 && i0 + k < hp.length(); k++) {
                        int pr = hp.isNull(i0 + k) ? 0 : hp.getInt(i0 + k);
                        if (pr >= 60) { rainIn = k; rainP = pr; break; }
                    }
                } catch (Exception ignored) {}
                final int fRainIn = rainIn, fRainP = rainP;
                if (fRainIn > 0) main.post(() -> cb.onRainSoon(fRainIn, fRainP));
                main.post(() -> cb.onWeather(temp, high, low, cond, code));
            } catch (Exception e) {
                main.post(cb::onError);
            }
        }).start();
    }

    /** WMO weather interpretation codes -> short label. */
    public static String describe(int code) {
        if (code == 0) return "Clear sky";
        if (code == 1) return "Mainly clear";
        if (code == 2) return "Partly cloudy";
        if (code == 3) return "Overcast";
        if (code == 45 || code == 48) return "Fog";
        if (code >= 51 && code <= 57) return "Drizzle";
        if (code >= 61 && code <= 67) return "Rain";
        if (code >= 71 && code <= 77) return "Snow";
        if (code >= 80 && code <= 82) return "Rain showers";
        if (code >= 85 && code <= 86) return "Snow showers";
        if (code >= 95) return "Thunderstorm";
        return "—";
    }

    /** True for codes that should show a sunny glyph. */
    public static boolean isSunny(int code) {
        return code <= 1;
    }
}
