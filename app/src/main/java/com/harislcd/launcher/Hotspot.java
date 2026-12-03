package com.harislcd.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.net.wifi.WifiNetworkSuggestion;
import android.os.Build;

import java.util.Collections;

/**
 * The owner's phone hotspot as a network Android may join by itself (Android 10+ "network suggestion"). Android
 * joins it whenever it is in range and the unit is not on another Wi-Fi it prefers; the first time, it asks the
 * owner to allow the app's suggestions. An app cannot do more than suggest: it cannot switch networks itself.
 * Whether the unit can be on the hotspot while wireless Android Auto uses its Wi-Fi depends on the unit's
 * Wi-Fi chip; only the car can tell. The name and password stay in the app's prefs on the unit and are never
 * logged or sent.
 */
final class Hotspot {
    private Hotspot() {}

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("carlcd", Context.MODE_PRIVATE); }

    static String name(Context c) { return prefs(c).getString("hs_ssid", ""); }

    static boolean hasPassword(Context c) { return !prefs(c).getString("hs_pass", "").isEmpty(); }

    /** Returns null when Android took it, otherwise the reason it did not. */
    static String save(Context c, String ssid, String password) {
        ssid = ssid == null ? "" : ssid.trim();
        String oldSsid = name(c), oldPass = prefs(c).getString("hs_pass", "");
        if (password == null || password.isEmpty()) password = ssid.equals(oldSsid) ? oldPass : "";   // keep the saved one
        if (Build.VERSION.SDK_INT < 29) return "this needs Android 10 or newer";
        WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm == null) return "no Wi-Fi on this unit";
        WifiNetworkSuggestion old = oldSsid.isEmpty() ? null : suggestion(oldSsid, oldPass);
        if (ssid.isEmpty()) {
            if (old != null) try { wm.removeNetworkSuggestions(Collections.singletonList(old)); } catch (Exception ignored) {}
            prefs(c).edit().remove("hs_ssid").remove("hs_pass").apply();
            Diag.log("hotspot", "removed");
            return null;
        }
        // check everything before anything is changed, so a typo never costs the hotspot that works
        if (ssid.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 32) return "a Wi-Fi name has at most 32 characters";
        if (!password.isEmpty()) {
            if (password.length() < 8 || password.length() > 63) return "a Wi-Fi password has 8 to 63 characters";
            for (int i = 0; i < password.length(); i++)
                if (password.charAt(i) < 32 || password.charAt(i) > 126) return "the password can only use plain letters, digits and symbols";
        }
        if (ssid.equals(oldSsid) && password.equals(oldPass)) return wm.isWifiEnabled() ? null : "saved, but Wi-Fi is switched off on the unit";
        WifiNetworkSuggestion fresh = suggestion(ssid, password);
        if (fresh == null) return "Android does not accept that name or password";
        // a suggestion for the same network replaces the old one only after it is removed; put it back if the new one fails
        if (old != null) try { wm.removeNetworkSuggestions(Collections.singletonList(old)); } catch (Exception ignored) {}
        int r;
        try { r = wm.addNetworkSuggestions(Collections.singletonList(fresh)); } catch (Exception e) { r = -1; }
        if (r != WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS && r != WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_DUPLICATE) {
            if (old != null) try { wm.addNetworkSuggestions(Collections.singletonList(old)); } catch (Exception ignored) {}
            Diag.log("hotspot", "Android refused the suggestion, status " + r);
            return "Android refused it (status " + r + ")";
        }
        prefs(c).edit().putString("hs_ssid", ssid).putString("hs_pass", password).apply();
        Diag.log("hotspot", "suggested to Android" + (password.isEmpty() ? " (open network)" : ""));
        if (!wm.isWifiEnabled()) return "saved, but Wi-Fi is switched off on the unit";
        return null;
    }

    private static WifiNetworkSuggestion suggestion(String ssid, String password) {
        if (Build.VERSION.SDK_INT < 29) return null;
        try {
            WifiNetworkSuggestion.Builder b = new WifiNetworkSuggestion.Builder().setSsid(ssid).setIsAppInteractionRequired(false);
            if (!password.isEmpty()) b.setWpa2Passphrase(password);
            return b.build();
        } catch (Exception e) { return null; }
    }

    /** A line for the settings page: is there internet, and how. */
    static String status(Context c) {
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return "Internet: unknown";
        Network n = cm.getActiveNetwork();
        NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
        if (nc == null || !nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return "Internet: not connected";
        String how = nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi"
                : nc.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) ? "Bluetooth (phone)"
                : nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "mobile data"
                : nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ? "USB / Ethernet" : "another link";
        boolean ok = nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        return "Internet: " + (ok ? "connected" : "connected, not checked yet") + " via " + how;
    }
}
