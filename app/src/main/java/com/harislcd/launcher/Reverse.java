package com.harislcd.launcher;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.Settings;

/**
 * Is the car reversing? The Drive themes show the car going backwards when it is.
 *
 * Two sources, either is enough:
 *  1. The unit's own reverse signal, if it has one. Head units that take the reverse-light wire usually put it in a
 *     system setting; the name differs between makers, so at start every setting whose name looks like one is
 *     listed in the diary (names and values only) and the first such setting is watched (value 1 = reversing).
 *     It is only believed once it has been seen to change, so a setting that merely has a reverse-like name and
 *     never moves cannot leave the car stuck in reverse.
 *  2. GPS. A car going backwards moves opposite to the way it faces. The way it faces is learnt while it drives
 *     forward (and follows it through turns, even slow U-turns). After a stop, moving off in the opposite direction
 *     at walking pace is reversing; it ends at the next stop or above 15 km/h, which nobody reverses at.
 */
final class Reverse {
    private static final String[] HINTS = {"revers", "back_car", "backcar", "rvc", "astern"};

    private String vendorKey;          // the unit's reverse setting, if one was found
    private Uri vendorTable;
    private String vendorFirst;        // its value when first read
    private boolean vendorMoved;       // it has changed since: it really follows the gear
    private float facing = -1f;        // degrees, the way the car faces; -1 until learnt
    private float lastBearing = -1f;
    private long lastFix;
    private boolean stoppedSinceForward = false;
    private boolean reversing = false;
    private int votes = 0;
    private long stillSince = 0;

    /** Looks once for a reverse setting on this unit and writes what it found in the diary. */
    void probe(Context c) {
        StringBuilder found = new StringBuilder();
        for (Uri table : new Uri[]{Settings.System.CONTENT_URI, Settings.Global.CONTENT_URI, Settings.Secure.CONTENT_URI}) {
            try (Cursor cur = c.getContentResolver().query(table, new String[]{"name", "value"}, null, null, null)) {
                if (cur == null) continue;
                while (cur.moveToNext()) {
                    String name = cur.getString(0);
                    if (name == null) continue;
                    String lower = name.toLowerCase(java.util.Locale.US);
                    for (String h : HINTS) {
                        if (!lower.contains(h)) continue;
                        found.append(table.getLastPathSegment()).append('/').append(name).append('=').append(cur.getString(1)).append("  ");
                        if (vendorKey == null && !lower.contains("backup")) { vendorKey = name; vendorTable = table; }
                        break;
                    }
                }
            } catch (Exception e) {
                Diag.logChange("reverse-probe-" + table.getLastPathSegment(), "can't list " + table.getLastPathSegment() + ": " + e.getClass().getSimpleName());
            }
        }
        Diag.log("reverse", found.length() == 0 ? "no reverse setting on this unit; using GPS" : "settings: " + found + "-> watching " + vendorKey);
    }

    /** The unit's own reverse signal: true or false, or null if it has none. */
    Boolean vendor(Context c) {
        if (vendorKey == null) return null;
        try {
            String v;
            if (Settings.System.CONTENT_URI.equals(vendorTable)) v = Settings.System.getString(c.getContentResolver(), vendorKey);
            else if (Settings.Global.CONTENT_URI.equals(vendorTable)) v = Settings.Global.getString(c.getContentResolver(), vendorKey);
            else v = Settings.Secure.getString(c.getContentResolver(), vendorKey);
            if (v == null) return null;
            v = v.trim().toLowerCase(java.util.Locale.US);
            if (vendorFirst == null) vendorFirst = v;
            if (!vendorMoved && !v.equals(vendorFirst)) { vendorMoved = true; Diag.log("reverse", vendorKey + " changed: following it"); }
            if (!vendorMoved) return null;
            return v.equals("1") || v.equals("true") || v.equals("on") || v.equals("r");
        } catch (Exception e) {
            return null;
        }
    }

    private static float diff(float a, float b) {
        float d = Math.abs(a - b) % 360f;
        return d > 180f ? 360f - d : d;
    }

    /** Every GPS fix: its raw speed in km/h (not the smoothed one: reversing is slow) and bearing if it has one. */
    void onFix(float rawKmh, boolean hasBearing, float bearing) {
        long now = System.currentTimeMillis();
        boolean fresh = now - lastFix < 5000;
        lastFix = now;
        if (rawKmh < 1.5f) {                                    // standing still
            if (stillSince == 0) stillSince = now;
            stoppedSinceForward = true;
            votes = 0;
            if (reversing && now - stillSince > 20000) set(false);   // parked after reversing
            lastBearing = -1f;
            return;
        }
        stillSince = 0;
        if (!hasBearing) return;
        if (rawKmh > 15f && reversing) set(false);
        if (!reversing) {
            if (facing < 0f || rawKmh > 12f) {
                // clearly driving forward: this is the way the car faces
                facing = facing < 0f ? bearing : (facing + angleStep(facing, bearing, 0.5f) + 360f) % 360f;
                stoppedSinceForward = false;
                votes = 0;
            } else if (diff(bearing, facing) > 140f && stoppedSinceForward && rawKmh >= 2f) {
                if (++votes >= 3) set(true);                    // moved off backwards
            } else if (fresh && lastBearing >= 0f && diff(bearing, lastBearing) < 30f && diff(bearing, facing) < 100f) {
                facing = (facing + angleStep(facing, bearing, 0.6f) + 360f) % 360f;   // turning slowly forward
                if (diff(bearing, facing) < 40f) stoppedSinceForward = false;
                votes = 0;
            }
        } else {
            // reversing: the car faces away from where it goes; follow it as the wheel turns
            float faces = (bearing + 180f) % 360f;
            if (fresh && lastBearing >= 0f && diff(bearing, lastBearing) < 30f) facing = (facing + angleStep(facing, faces, 0.6f) + 360f) % 360f;
            if (diff(bearing, facing) < 40f && ++votes >= 3) set(false);   // actually going forward
            else if (diff(bearing, facing) >= 40f) votes = 0;
        }
        lastBearing = bearing;
    }

    private static float angleStep(float from, float to, float k) {
        float d = ((to - from + 540f) % 360f) - 180f;
        return d * k;
    }

    private void set(boolean r) {
        if (r == reversing) return;
        reversing = r;
        votes = 0;
        if (!r) stoppedSinceForward = false;
        Diag.log("reverse", r ? "reversing (GPS)" : "not reversing (GPS)");
    }

    boolean gpsReversing() { return reversing; }
}
