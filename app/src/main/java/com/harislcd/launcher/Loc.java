package com.harislcd.launcher;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.LocationListener;
import android.location.LocationManager;

/**
 * 2.35, from a review of the whole app: the location permission and listening, shared by the home screen, the compass
 * and the Sport timer. Android 12 and later refuse a request for precise location alone (no dialog at all) and let the
 * user grant only approximate location, so both are asked for and either is enough to listen. A provider is listened to
 * whether or not it is on yet: Android tells a listener when its provider comes on only if it was already registered,
 * so a GPS still settling at boot used to leave the speed blank until the screen was opened again.
 */
final class Loc {
    private Loc() {}

    static final String[] PERMS = {Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION};

    static boolean granted(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Listens to GPS (every gpsMs) and, if netMs > 0, the network provider. False without permission or providers. */
    static boolean listen(LocationManager lm, LocationListener l, long gpsMs, long netMs) {
        if (lm == null) return false;
        boolean any = false;
        java.util.List<String> all = lm.getAllProviders();
        try {
            if (all.contains(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, gpsMs, 0f, l);
                any = true;
            }
            if (netMs > 0 && all.contains(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, netMs, 0f, l);
                any = true;
            }
        } catch (SecurityException | IllegalArgumentException e) {
            Diag.err("gps", "listening", e);
            return any;
        }
        return any;
    }
}
