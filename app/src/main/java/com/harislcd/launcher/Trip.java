package com.harislcd.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;

/**
 * The trip computer and the parked spot, from GPS fixes only (the unit gives no other car data).
 * Distance and drive time count while the car moves; the trip starts again by itself when the car
 * moves off after standing for four hours, or when the owner resets it.
 * Each time the car comes to a stop, where and when is kept; the last stop before the unit switched off is
 * the parked spot. All of it stays in the app's prefs on the unit and is never logged or sent.
 */
final class Trip {
    private Trip() {}

    static final long RESET_AFTER_MS = 4 * 3600_000L;
    // The unit switches off with the ignition, often seconds after the car stops, so every stop is kept;
    // the last one before the unit went off is where the car was parked.
    private static final long PARKED_AFTER_MS = 5_000L;
    private static final float MOVING_KMH = 3f;

    // the live trip, loaded once and written back every ten seconds or so
    private static boolean loaded = false;
    static double metres = 0;
    static long driveMs = 0;
    static float topKmh = 0;
    static long startedAt = 0, lastMovingAt = 0;
    private static long lastMovingMono = 0;   // 2.35: when it last moved since boot, on the monotonic clock
    private static Location last;              // the previous fix while moving
    private static long lastFixAt = 0, savedAt = 0, stoppedSince = 0;   // lastFixAt on the monotonic clock
    private static boolean parkedSaved = true;

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("carlcd", Context.MODE_PRIVATE); }

    static synchronized void load(Context c) {
        if (loaded) return;
        SharedPreferences p = prefs(c);
        metres = p.getFloat("trip_m", 0f);
        driveMs = p.getLong("trip_ms", 0L);
        topKmh = p.getFloat("trip_top", 0f);
        startedAt = p.getLong("trip_start", 0L);
        lastMovingAt = p.getLong("trip_last", 0L);
        loaded = true;
    }

    static synchronized void save(Context c) {
        if (!loaded) return;                       // nothing read yet: writing now would wipe the stored trip
        prefs(c).edit().putFloat("trip_m", (float) metres).putLong("trip_ms", driveMs).putFloat("trip_top", topKmh)
                .putLong("trip_start", startedAt).putLong("trip_last", lastMovingAt).apply();
        savedAt = System.currentTimeMillis();
    }

    /** Where the car is now (memory only, for "Set to here" on the Drive page); null until GPS has a fix. */
    static volatile double[] here;

    /**
     * 2.29: the trips that ended (by Start a new trip, or by a new day's driving), newest first, the last 12 kept in
     * prefs `trip_hist` as {start, end, metres, drive ms, top km/h}. Short ones (under half a kilometre) are not kept.
     */
    private static void archive(Context c) {
        if (metres < 500 || startedAt == 0) return;
        try {
            org.json.JSONArray old = new org.json.JSONArray(prefs(c).getString("trip_hist", "[]")), now = new org.json.JSONArray();
            now.put(new org.json.JSONArray().put(startedAt).put(lastMovingAt).put(Math.round(metres)).put(driveMs).put(Math.round(topKmh)));
            for (int i = 0; i < old.length() && now.length() < 12; i++) now.put(old.get(i));
            prefs(c).edit().putString("trip_hist", now.toString()).apply();
        } catch (Exception e) { Diag.err("trip", "history", e); }
    }

    /** The kept trips, newest first: each {start, end, metres, drive ms, top km/h}. */
    static java.util.List<long[]> history(Context c) {
        java.util.List<long[]> out = new java.util.ArrayList<>();
        try {
            org.json.JSONArray h = new org.json.JSONArray(prefs(c).getString("trip_hist", "[]"));
            for (int i = 0; i < h.length(); i++) {
                org.json.JSONArray r = h.getJSONArray(i);
                out.add(new long[]{r.getLong(0), r.getLong(1), r.getLong(2), r.getLong(3), r.getLong(4)});
            }
        } catch (Exception ignored) {}
        return out;
    }

    static synchronized void reset(Context c) {
        load(c);
        archive(c);
        metres = 0; driveMs = 0; topKmh = 0; startedAt = 0; last = null;
        save(c);
        Diag.log("trip", "reset");
    }

    /**
     * One GPS fix with the smoothed speed shown on the home screen and the fix's own (raw) speed. Intervals use
     * the monotonic clock: head units often set the wall clock some time after boot, and a jump would break them.
     */
    static synchronized void onFix(Context c, Location loc, float kmh, float rawKmh) {
        load(c);
        long now = System.currentTimeMillis(), mono = android.os.SystemClock.elapsedRealtime();
        boolean moving = kmh >= MOVING_KMH && rawKmh >= 1f;
        if (moving) {
            // a new day's driving: a new trip. Once it has moved since boot the monotonic clock decides, so the wall clock
            // being set mid-drive (head units set it late) no longer ends the trip (2.35)
            boolean longStop = lastMovingMono > 0 ? mono - lastMovingMono > RESET_AFTER_MS
                    : lastMovingAt == 0 || now - lastMovingAt > RESET_AFTER_MS;
            if (longStop) {
                if (driveMs > 0) Diag.log("trip", "new trip after a long stop");
                archive(c);
                metres = 0; driveMs = 0; topKmh = 0; startedAt = now; last = null;
            }
            if (startedAt == 0) startedAt = now;
            long dt = mono - lastFixAt;
            if (last != null && lastFixAt > 0 && dt > 0 && dt < 10_000) {
                float d = last.distanceTo(loc);
                // skip jumps no car makes (a fix that wandered off), allowing for the speed and a margin
                if (d < Math.max(60f, kmh / 3.6f * dt / 1000f * 2.5f)) metres += d;
                driveMs += dt;
            }
            topKmh = Math.max(topKmh, kmh);
            last = loc;
            lastMovingAt = now;
            lastMovingMono = mono;
            stoppedSince = 0;
            parkedSaved = false;
        } else {
            last = null;
            if (stoppedSince == 0) stoppedSince = now;
            // kept on the first fix of a stop (the unit may lose power seconds later) and once more when the
            // car has settled, in case the first fix was still rolling
            boolean settled = now - stoppedSince >= PARKED_AFTER_MS;
            if (!parkedSaved && (rawKmh < 3f || settled)) {
                prefs(c).edit().putFloat("park_lat", (float) loc.getLatitude()).putFloat("park_lon", (float) loc.getLongitude())
                        .putLong("park_at", stoppedSince).apply();
                if (settled) parkedSaved = true;
                if (settled) Diag.log("trip", "parked spot kept");   // the place itself is never written to the log
            }
        }
        lastFixAt = mono;
        if (now - savedAt > 10_000) save(c);
    }

    static double avgKmh() { return driveMs < 30_000 ? 0 : metres / 1000.0 / (driveMs / 3600_000.0); }

    static long parkedAt(Context c) { return prefs(c).getLong("park_at", 0L); }

    static double[] parkedPlace(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.contains("park_lat")) return null;
        return new double[]{p.getFloat("park_lat", 0f), p.getFloat("park_lon", 0f)};
    }
}
