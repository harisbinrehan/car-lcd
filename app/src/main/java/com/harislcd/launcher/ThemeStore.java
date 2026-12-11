package com.harislcd.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.util.TypedValue;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;

/** The saved theme and light/dark mode, and everything that depends on them. */
final class ThemeStore {
    private ThemeStore() {}

    /** key, label. Every theme has a light and a dark version. */
    static final String[][] THEMES = {
            {"classic", "Classic"},
            {"crimson", "Crimson"},
            {"ivory", "Ivory"},
            {"gold", "Gold"},
            {"forest", "Forest"},
            {"violet", "Violet"},
            {"silver", "Silver"},
            {"sky", "Sky"},
            {"noir", "Noir"},
            {"amber", "Amber"},
            {"nordic", "Nordic"},
            {"midnight", "Midnight"},
            {"mocha", "Mocha"},
            {"carbon", "Carbon"},
            // 2.11: ten themes after the world's best-loved interfaces (tools/gen/palettes.py says which)
            {"glass", "Glass"},
            {"halo", "Halo"},
            {"nocturne", "Nocturne"},
            {"wave", "Wave"},
            {"lagoon", "Lagoon"},
            {"trail", "Trail"},
            {"tonal", "Tonal"},
            {"panorama", "Panorama"},
            {"dusk", "Dusk"},
            {"campfire", "Campfire"},
            // 2.12: after famous premium car interfaces and paid car launchers; Velocity, Chrono, Dot and Pilot have no car
            {"velocity", "Velocity"},
            {"chrono", "Chrono"},
            {"apex", "Apex"},
            {"outrun", "Outrun"},
            {"dot", "Dot"},
            {"cockpit", "Cockpit"},
            {"pilot", "Pilot"},
            // 2.14: after design famous well beyond cars; Bauhaus has no car
            {"aurora", "Aurora"},
            {"kumiko", "Kumiko"},
            {"aero", "Aero"},
            {"gazette", "Gazette"},
            {"starlight", "Starlight"},
            {"bauhaus", "Bauhaus"},
    };

    /** auto = follow the car's lights, sun = dark from sunset to sunrise, light, dark */
    static final String[] MODES = {"auto", "sun", "light", "dark"};

    /**
     * The unit's MCU reports the parking/head lights in this system setting:
     * 1 = lights on (the unit also dims the screen), 0 = lights off.
     */
    static final String LIGHTS_SETTING = "carletter_night_mode";

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("carlcd", Context.MODE_PRIVATE);
    }

    static String theme(Context c) {
        String t = prefs(c).getString("theme", "classic");
        if (t.equals("auto") || t.equals("light") || t.equals("dark")) {   // older versions stored the mode here
            prefs(c).edit().putString("mode", t).putString("theme", "classic").apply();
            return "classic";
        }
        return label(t) == null ? "classic" : t;
    }

    static String label(String key) {
        for (String[] t : THEMES) if (t[0].equals(key)) return t[1];
        return null;
    }

    // ---------- favourite and deleted themes ----------

    static java.util.Set<String> favourites(Context c) { return new java.util.HashSet<>(prefs(c).getStringSet("theme_favs", new java.util.HashSet<>())); }

    static java.util.Set<String> deleted(Context c) { return new java.util.HashSet<>(prefs(c).getStringSet("theme_deleted", new java.util.HashSet<>())); }

    static boolean toggleFavourite(Context c, String key) {
        java.util.Set<String> f = favourites(c);
        boolean now = !f.remove(key);
        if (now) f.add(key);
        prefs(c).edit().putStringSet("theme_favs", f).apply();
        return now;
    }

    /** Hides a theme from the Themes page. The theme in use cannot be deleted, so at least one always stays. */
    static boolean delete(Context c, String key) {
        if (key.equals(theme(c))) return false;
        java.util.Set<String> d = deleted(c);
        d.add(key);
        java.util.Set<String> f = favourites(c);
        if (f.remove(key)) prefs(c).edit().putStringSet("theme_favs", f).apply();
        prefs(c).edit().putStringSet("theme_deleted", d).apply();
        return true;
    }

    /** Brings every deleted theme back; returns how many there were. */
    static int restoreAll(Context c) {
        int n = deleted(c).size();
        prefs(c).edit().remove("theme_deleted").apply();
        return n;
    }

    /** The themes the Themes page shows: favourites first, then the rest, each group in the usual order. */
    static java.util.List<String[]> shown(Context c) {
        java.util.Set<String> f = favourites(c), d = deleted(c);
        java.util.List<String[]> out = new java.util.ArrayList<>();
        for (String[] t : THEMES) if (f.contains(t[0]) && !d.contains(t[0])) out.add(t);
        for (String[] t : THEMES) if (!f.contains(t[0]) && !d.contains(t[0])) out.add(t);
        return out;
    }

    // ---------- feature switches (the Car LCD settings page) ----------

    static boolean flag(Context c, String key, boolean def) { return prefs(c).getBoolean(key, def); }

    static void setFlag(Context c, String key, boolean on) { prefs(c).edit().putBoolean(key, on).apply(); }

    static int speedLimit(Context c) { return prefs(c).getInt("speed_limit", 0); }   // km/h, 0 = no warning

    static void setSpeedLimit(Context c, int kmh) { prefs(c).edit().putInt("speed_limit", kmh).apply(); }

    /**
     * Where the sun is worked out for: the last GPS position, rounded to about 10 km (that is plenty for
     * sunrise and sunset). Kept on the unit only and never logged.
     */
    static void saveSunPlace(Context c, double lat, double lon) {
        float la = Math.round(lat * 10) / 10f, lo = Math.round(lon * 10) / 10f;
        SharedPreferences p = prefs(c);
        if (p.getFloat("sun_lat", 999f) != la || p.getFloat("sun_lon", 999f) != lo)
            p.edit().putFloat("sun_lat", la).putFloat("sun_lon", lo).apply();
    }

    static void saveTheme(Context c, String theme) { prefs(c).edit().putString("theme", theme).apply(); }

    static String mode(Context c) { return prefs(c).getString("mode", "auto"); }

    /**
     * The text for the car's number plate. The pictures ship with a blank plate (the app and its source are
     * public); the owner types their own on the Themes page and it stays on this unit only. Never log it.
     */
    static String plate(Context c) { return prefs(c).getString("plate", ""); }

    static void savePlate(Context c, String text) { prefs(c).edit().putString("plate", text == null ? "" : text.trim()).apply(); }

    static void saveMode(Context c, String mode) { prefs(c).edit().putString("mode", mode).apply(); }

    static int style(String theme) {
        switch (theme) {
            case "crimson": return R.style.Theme_CarLCD_Crimson;
            case "ivory": return R.style.Theme_CarLCD_Ivory;
            case "gold": return R.style.Theme_CarLCD_Gold;
            case "forest": return R.style.Theme_CarLCD_Forest;
            case "violet": return R.style.Theme_CarLCD_Violet;
            case "silver": return R.style.Theme_CarLCD_Silver;
            case "sky": return R.style.Theme_CarLCD_Sky;
            case "noir": return R.style.Theme_CarLCD_Noir;
            case "amber": return R.style.Theme_CarLCD_Amber;
            case "nordic": return R.style.Theme_CarLCD_Nordic;
            case "midnight": return R.style.Theme_CarLCD_Midnight;
            case "mocha": return R.style.Theme_CarLCD_Mocha;
            case "carbon": return R.style.Theme_CarLCD_Carbon;
            case "glass": return R.style.Theme_CarLCD_Glass;
            case "halo": return R.style.Theme_CarLCD_Halo;
            case "nocturne": return R.style.Theme_CarLCD_Nocturne;
            case "wave": return R.style.Theme_CarLCD_Wave;
            case "lagoon": return R.style.Theme_CarLCD_Lagoon;
            case "trail": return R.style.Theme_CarLCD_Trail;
            case "tonal": return R.style.Theme_CarLCD_Tonal;
            case "panorama": return R.style.Theme_CarLCD_Panorama;
            case "dusk": return R.style.Theme_CarLCD_Dusk;
            case "campfire": return R.style.Theme_CarLCD_Campfire;
            case "velocity": return R.style.Theme_CarLCD_Velocity;
            case "chrono": return R.style.Theme_CarLCD_Chrono;
            case "apex": return R.style.Theme_CarLCD_Apex;
            case "outrun": return R.style.Theme_CarLCD_Outrun;
            case "dot": return R.style.Theme_CarLCD_Dot;
            case "cockpit": return R.style.Theme_CarLCD_Cockpit;
            case "pilot": return R.style.Theme_CarLCD_Pilot;
            case "aurora": return R.style.Theme_CarLCD_Aurora;
            case "kumiko": return R.style.Theme_CarLCD_Kumiko;
            case "aero": return R.style.Theme_CarLCD_Aero;
            case "gazette": return R.style.Theme_CarLCD_Gazette;
            case "starlight": return R.style.Theme_CarLCD_Starlight;
            case "bauhaus": return R.style.Theme_CarLCD_Bauhaus;
            default: return R.style.Theme_CarLCD;
        }
    }

    /** Each theme has its own arrangement of the same apps and widgets. */
    static int layout(String theme) {
        switch (theme) {
            case "crimson": return R.layout.activity_main_crimson;
            case "ivory": return R.layout.activity_main_ivory;
            case "gold": return R.layout.activity_main_gold;
            case "forest": return R.layout.activity_main_forest;
            case "violet": return R.layout.activity_main_violet;
            case "silver": return R.layout.activity_main_silver;
            case "sky": return R.layout.activity_main_sky;
            case "noir": return R.layout.activity_main_noir;
            case "amber": return R.layout.activity_main_amber;
            case "nordic": return R.layout.activity_main_nordic;
            case "midnight": return R.layout.activity_main_midnight;
            case "mocha": return R.layout.activity_main_mocha;
            case "carbon": return R.layout.activity_main_carbon;
            case "glass": return R.layout.activity_main_glass;
            case "halo": return R.layout.activity_main_halo;
            case "nocturne": return R.layout.activity_main_nocturne;
            case "wave": return R.layout.activity_main_wave;
            case "lagoon": return R.layout.activity_main_lagoon;
            case "trail": return R.layout.activity_main_trail;
            case "tonal": return R.layout.activity_main_tonal;
            case "panorama": return R.layout.activity_main_panorama;
            case "dusk": return R.layout.activity_main_dusk;
            case "campfire": return R.layout.activity_main_campfire;
            case "velocity": return R.layout.activity_main_velocity;
            case "chrono": return R.layout.activity_main_chrono;
            case "apex": return R.layout.activity_main_apex;
            case "outrun": return R.layout.activity_main_outrun;
            case "dot": return R.layout.activity_main_dot;
            case "cockpit": return R.layout.activity_main_cockpit;
            case "pilot": return R.layout.activity_main_pilot;
            case "aurora": return R.layout.activity_main_aurora;
            case "kumiko": return R.layout.activity_main_kumiko;
            case "aero": return R.layout.activity_main_aero;
            case "gazette": return R.layout.activity_main_gazette;
            case "starlight": return R.layout.activity_main_starlight;
            case "bauhaus": return R.layout.activity_main_bauhaus;
            default: return R.layout.activity_main;
        }
    }

    static boolean lightsOn(Context c) {
        return Settings.System.getInt(c.getContentResolver(), LIGHTS_SETTING, 0) == 1;
    }

    /** Auto follows the car's lights (lights on = dark), sun is dark between sunset and sunrise. */
    static boolean isDark(Context c) {
        String m = mode(c);
        if (m.equals("sun")) {
            SharedPreferences p = prefs(c);
            float la = p.getFloat("sun_lat", 999f), lo = p.getFloat("sun_lon", 999f);
            if (la == 999f) { la = 31.5f; lo = 74.4f; }   // the city-level default until GPS has had a fix
            return Sun.isNight(la, lo, System.currentTimeMillis());
        }
        return m.equals("auto") ? lightsOn(c) : m.equals("dark");
    }

    /** Returns true if the day/night mode changed (AppCompat then recreates the screen by itself). */
    static boolean applyNight(Context c) {
        int want = isDark(c) ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO;
        if (AppCompatDelegate.getDefaultNightMode() == want) return false;
        AppCompatDelegate.setDefaultNightMode(want);
        return true;
    }

    /** Resolves one of the cXxx theme colours. */
    static int color(Context c, int attr) {
        TypedValue v = new TypedValue();
        c.getTheme().resolveAttribute(attr, v, true);
        return v.resourceId != 0 ? ContextCompat.getColor(c, v.resourceId) : v.data;
    }
}
